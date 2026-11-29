package com.example.expensetracker.core.network.rates;

import java.util.Map;

import retrofit2.Call;
import retrofit2.http.GET;

/**
 * Free daily rates, no API key: https://www.exchangerate-api.com/docs/free
 * Based on USD: with VND as the base the API rounds rates to 2 significant digits (1 $ ≈ 25,641 ₫ instead of 25,831).
 */
public interface ExchangeRateApi {
    @GET("v6/latest/USD")
    Call<Response> latestFromUsd();

    class Response {
        /** "success" or "error". */
        public String result;
        /** Units of each currency for 1 USD. */
        public Map<String, Double> rates;
    }
}
