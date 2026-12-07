package com.example.voiceassistant.features.markets;

import java.util.Arrays;
import java.util.List;

/** About a hundred US large caps (the S&P 100 as it stood in 2026), Yahoo symbols. Fixed on purpose: no list is fetched. */
public final class UsUniverse {
    private UsUniverse() {}

    private static final String[] SYMBOLS = (
            "AAPL MSFT AMZN NVDA GOOGL META BRK-B TSLA AVGO LLY JPM V UNH XOM MA JNJ PG HD COST ABBV MRK CVX KO PEP ADBE WMT CRM BAC MCD CSCO "
                    + "ACN TMO NFLX ABT LIN AMD DHR TXN DIS WFC VZ CMCSA PM INTU NKE QCOM IBM AMGN HON UNP RTX LOW SPGI CAT GE INTC ORCL T NEE UPS "
                    + "PFE BA GS MS BLK SCHW AXP DE LMT MDT GILD ISRG BKNG SBUX MDLZ ADI AMT TJX PLD SYK CVS MMC CB CI SO DUK MO BMY C USB COP PYPL "
                    + "TMUS UBER NOW PANW MU AMAT LRCX BK").split(" ");

    public static List<String> symbols() {
        return Arrays.asList(SYMBOLS);
    }
}
