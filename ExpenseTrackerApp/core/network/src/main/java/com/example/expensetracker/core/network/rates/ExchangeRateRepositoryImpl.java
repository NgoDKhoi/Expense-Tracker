package com.example.expensetracker.core.network.rates;

import com.example.expensetracker.core.domain.Result;
import com.example.expensetracker.core.domain.repository.IExchangeRateRepository;
import com.example.expensetracker.core.network.auth.AuthErrorMapper;

import java.util.HashMap;
import java.util.Map;

import javax.inject.Inject;
import javax.inject.Singleton;

import retrofit2.Response;

@Singleton
public class ExchangeRateRepositoryImpl implements IExchangeRateRepository {
    private final ExchangeRateApi api;

    @Inject
    public ExchangeRateRepositoryImpl(ExchangeRateApi api) {
        this.api = api;
    }

    @Override
    public Result<Map<String, Double>> fetchVndPerUnit() {
        try {
            Response<ExchangeRateApi.Response> response = api.latestFromUsd().execute();
            ExchangeRateApi.Response body = response.body();
            if (!response.isSuccessful() || body == null || !"success".equals(body.result) || body.rates == null) {
                return Result.error("Không lấy được tỉ giá", null);
            }
            return Result.success(toVndPerUnit(body.rates));
        } catch (Exception e) {
            // IOException when offline, JsonParseException if the free API changes its format.
            return Result.error(AuthErrorMapper.NETWORK, e);
        }
    }

    /** From "units per 1 USD" to "VND per 1 unit": VND per X = (VND per USD) / (X per USD). */
    static Map<String, Double> toVndPerUnit(Map<String, Double> perUsd) {
        Map<String, Double> out = new HashMap<>();
        Double vnd = perUsd.get("VND");
        if (vnd == null || vnd <= 0) return out;
        for (Map.Entry<String, Double> e : perUsd.entrySet()) {
            Double rate = e.getValue();
            if (rate != null && rate > 0) out.put(e.getKey(), vnd / rate);
        }
        return out;
    }
}
