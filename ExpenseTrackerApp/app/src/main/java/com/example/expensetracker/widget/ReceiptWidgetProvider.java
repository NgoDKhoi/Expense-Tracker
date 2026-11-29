package com.example.expensetracker.widget;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.util.Log;
import android.widget.RemoteViews;

import com.example.expensetracker.ExpenseTrackerApplication;
import com.example.expensetracker.MainActivity;
import com.example.expensetracker.R;
import com.example.expensetracker.core.domain.model.TransactionModel;
import com.example.expensetracker.core.domain.repository.ITransactionRepository;
import com.example.expensetracker.di.AppComponent;
import com.example.expensetracker.util.CurrencyFormatter;
import com.example.expensetracker.viewmodel.GamificationViewModel;

import java.util.Calendar;

/**
 * Home-screen widget like Locket's: the newest receipt photo, today's spending against the daily limit,
 * and a camera button that opens the app on the camera page.
 */
public class ReceiptWidgetProvider extends AppWidgetProvider {
    private static final String TAG = "ReceiptWidget";
    // RemoteViews bitmaps are copied across processes; keep them small.
    static final int MAX_PHOTO_SIDE = 480;

    /** Redraws every placed widget. Safe to call from any thread, and cheap when no widget is placed. */
    public static void requestUpdate(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        int[] ids = manager.getAppWidgetIds(new ComponentName(context, ReceiptWidgetProvider.class));
        if (ids.length == 0) return;
        Intent intent = new Intent(context, ReceiptWidgetProvider.class)
                .setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids);
        context.sendBroadcast(intent);
    }

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] appWidgetIds) {
        // Room must not be read on the main thread: finish on the app's executor.
        PendingResult pending = goAsync();
        AppComponent component = ((ExpenseTrackerApplication) context.getApplicationContext()).getAppComponent();
        component.executor().execute(() -> {
            try {
                RemoteViews views = buildViews(context, component.transactionRepository());
                manager.updateAppWidget(appWidgetIds, views);
            } catch (RuntimeException e) {
                Log.w(TAG, "Widget update failed", e);
            } finally {
                pending.finish();
            }
        });
    }

    private static RemoteViews buildViews(Context context, ITransactionRepository repository) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_receipt);

        long[] today = todayRange();
        double spentToday = repository.getTotalExpenseNow(today[0], today[1]);
        views.setTextViewText(R.id.widget_today, context.getString(R.string.widget_today_with_limit,
                CurrencyFormatter.formatCompact(context, spentToday),
                CurrencyFormatter.formatCompact(context, dailyLimit(context))));

        TransactionModel latest = repository.getLatestNow();
        if (latest == null) {
            views.setTextViewText(R.id.widget_amount, context.getString(R.string.widget_empty_title));
            views.setTextViewText(R.id.widget_category, context.getString(R.string.widget_empty_desc));
            views.setImageViewResource(R.id.widget_photo, R.drawable.bg_default_receipt_expense);
        } else {
            boolean income = "INCOME".equals(latest.getType());
            views.setTextViewText(R.id.widget_amount,
                    (income ? "+ " : "- ") + CurrencyFormatter.formatFull(context, latest.getAmount()));
            String category = latest.getCategory() != null ? latest.getCategory() : "";
            String note = latest.getNote() != null && !latest.getNote().trim().isEmpty() ? " · " + latest.getNote().trim() : "";
            views.setTextViewText(R.id.widget_category, category + note);
            Bitmap photo = loadPhoto(latest.getImageUri());
            if (photo != null) {
                views.setImageViewBitmap(R.id.widget_photo, photo);
            } else {
                views.setImageViewResource(R.id.widget_photo,
                        income ? R.drawable.bg_default_receipt_income : R.drawable.bg_default_receipt_expense);
            }
        }

        views.setOnClickPendingIntent(R.id.widget_root, openApp(context, false));
        views.setOnClickPendingIntent(R.id.widget_camera, openApp(context, true));
        return views;
    }

    private static PendingIntent openApp(Context context, boolean camera) {
        Intent intent = new Intent(context, MainActivity.class)
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra(MainActivity.EXTRA_OPEN_CAMERA, camera);
        // Different request codes, or Android would reuse one PendingIntent for both taps.
        return PendingIntent.getActivity(context, camera ? 1 : 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** Same limit the piggy pet uses (GamificationViewModel), stored in VND. */
    private static double dailyLimit(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(CurrencyFormatter.PREFS_NAME, Context.MODE_PRIVATE);
        long fallback = Double.doubleToRawLongBits(GamificationViewModel.DEFAULT_DAILY_BUDGET_LIMIT);
        double limit = Double.longBitsToDouble(prefs.getLong(GamificationViewModel.KEY_DAILY_BUDGET_LIMIT, fallback));
        return limit > 0 ? limit : GamificationViewModel.DEFAULT_DAILY_BUDGET_LIMIT;
    }

    private static long[] todayRange() {
        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        long start = c.getTimeInMillis();
        c.add(Calendar.DAY_OF_MONTH, 1);
        return new long[]{start, c.getTimeInMillis() - 1};
    }

    /** The photo shrunk to about MAX_PHOTO_SIDE, or null when there is none or it can't be read. */
    private static Bitmap loadPhoto(String imageUri) {
        if (imageUri == null) return null;
        Uri uri = Uri.parse(imageUri);
        if (!"file".equals(uri.getScheme()) || uri.getPath() == null) return null;
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(uri.getPath(), bounds);
        if (bounds.outWidth <= 0) return null;
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight);
        return BitmapFactory.decodeFile(uri.getPath(), options);
    }

    /** Smallest power of two that brings the longer side down to MAX_PHOTO_SIDE or less. */
    static int sampleSize(int width, int height) {
        int longer = Math.max(width, height);
        int sample = 1;
        while (longer / sample > MAX_PHOTO_SIDE) sample *= 2;
        return sample;
    }
}
