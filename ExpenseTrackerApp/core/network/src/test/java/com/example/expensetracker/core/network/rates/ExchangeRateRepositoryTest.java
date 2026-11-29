package com.example.expensetracker.core.network.rates;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.expensetracker.core.domain.Result;
import com.google.gson.Gson;

import org.junit.Test;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

import okhttp3.MediaType;
import okhttp3.ResponseBody;
import retrofit2.Call;
import retrofit2.Response;

public class ExchangeRateRepositoryTest {

    @SuppressWarnings("unchecked")
    private static Result<Map<String, Double>> fetch(Response<ExchangeRateApi.Response> response) throws IOException {
        ExchangeRateApi api = mock(ExchangeRateApi.class);
        Call<ExchangeRateApi.Response> call = mock(Call.class);
        when(api.latestFromUsd()).thenReturn(call);
        when(call.execute()).thenReturn(response);
        return new ExchangeRateRepositoryImpl(api).fetchVndPerUnit();
    }

    @Test
    public void success_returnsVndPerUnit() throws IOException {
        // Shape of https://open.er-api.com/v6/latest/USD (values of 29/11/2026)
        ExchangeRateApi.Response body = new Gson().fromJson(
                "{\"result\":\"success\",\"base_code\":\"USD\",\"rates\":{\"USD\":1,\"VND\":25831.459495,\"EUR\":0.913638}}",
                ExchangeRateApi.Response.class);

        Result<Map<String, Double>> result = fetch(Response.success(body));

        assertTrue(result.isSuccess());
        assertEquals(25831.459495, result.getData().get("USD"), 1e-6);
        assertEquals(28273.2, result.getData().get("EUR"), 0.1);
        assertEquals(1, result.getData().get("VND"), 1e-9);
    }

    @Test
    public void conversion_skipsInvalidRates_andNeedsVnd() {
        Map<String, Double> perUsd = new HashMap<>();
        perUsd.put("VND", 26_000.0);
        perUsd.put("EUR", 0.0);
        perUsd.put("GBP", null);
        Map<String, Double> out = ExchangeRateRepositoryImpl.toVndPerUnit(perUsd);
        assertFalse(out.containsKey("EUR"));
        assertFalse(out.containsKey("GBP"));

        perUsd.remove("VND");
        assertTrue(ExchangeRateRepositoryImpl.toVndPerUnit(perUsd).isEmpty());
    }

    @Test
    public void apiError_isAnError() throws IOException {
        ExchangeRateApi.Response body = new Gson().fromJson(
                "{\"result\":\"error\",\"error-type\":\"unsupported-code\"}", ExchangeRateApi.Response.class);
        assertFalse(fetch(Response.success(body)).isSuccess());
        assertFalse(fetch(Response.error(500, ResponseBody.create(MediaType.get("text/plain"), "down"))).isSuccess());
    }

    @Test
    public void offline_isAnError() throws IOException {
        ExchangeRateApi api = mock(ExchangeRateApi.class);
        @SuppressWarnings("unchecked") Call<ExchangeRateApi.Response> call = mock(Call.class);
        when(api.latestFromUsd()).thenReturn(call);
        when(call.execute()).thenThrow(new IOException("no network"));
        assertFalse(new ExchangeRateRepositoryImpl(api).fetchVndPerUnit().isSuccess());
    }
}
