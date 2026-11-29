package com.example.expensetracker.core.domain.repository;

import com.example.expensetracker.core.domain.Result;

import java.util.Map;

/** Current exchange rates. Blocks on the network; run it off the main thread. */
public interface IExchangeRateRepository {
    /** VND for 1 unit of each currency, keyed by ISO code (e.g. "USD" -> 25831.46). Only valid (> 0) rates. */
    Result<Map<String, Double>> fetchVndPerUnit();
}
