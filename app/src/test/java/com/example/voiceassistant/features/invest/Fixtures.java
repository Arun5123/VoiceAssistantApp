package com.example.voiceassistant.features.invest;

import java.time.LocalDate;
import java.time.ZoneOffset;

/** Small market-data replies in the shape the real services send (trimmed from live replies of 2026-11-13). */
final class Fixtures {
    private Fixtures() {}

    static final LocalDate TODAY = LocalDate.of(2026, 11, 13);

    /** 09:15 IST on {@code day}, as Yahoo stamps a daily candle. */
    static long stamp(LocalDate day) {
        return day.atTime(3, 45).toEpochSecond(ZoneOffset.UTC);
    }

    /** A chart reply: closes a year ago, 40 days ago, yesterday and today, with two past dividends. */
    static String chart(String symbol, String type, double price, double prev, double monthAgo, double yearAgo, double high, double low) {
        LocalDate t = TODAY;
        return "{\"chart\":{\"result\":[{\"meta\":{\"currency\":\"INR\",\"symbol\":\"" + symbol + "\",\"instrumentType\":\"" + type + "\","
                + "\"regularMarketTime\":" + (stamp(t) + 20000) + ",\"gmtoffset\":19800,\"regularMarketPrice\":" + price + ","
                + "\"fiftyTwoWeekHigh\":" + high + ",\"fiftyTwoWeekLow\":" + low + ",\"longName\":\"Test Company Limited\",\"chartPreviousClose\":1.0},"
                + "\"timestamp\":[" + stamp(t.minusDays(364)) + "," + stamp(t.minusDays(40)) + "," + stamp(t.minusDays(2)) + "," + stamp(t.minusDays(1)) + "," + stamp(t) + "],"
                + "\"events\":{\"dividends\":{\"1\":{\"amount\":6.5,\"date\":" + stamp(t.minusDays(280)) + "},\"2\":{\"amount\":8.0,\"date\":" + stamp(t.minusDays(170)) + "},"
                + "\"0\":{\"amount\":5.0,\"date\":" + stamp(t.minusDays(500)) + "}}},"
                + "\"indicators\":{\"quote\":[{\"close\":[" + yearAgo + "," + monthAgo + ",null," + prev + "," + price + "]}]}}],\"error\":null}}";
    }

    static Quote quote(String symbol, double price, double prev, double monthAgo, double yearAgo, double high, double low) {
        return Quote.parse(chart(symbol, "EQUITY", price, prev, monthAgo, yearAgo, high, low));
    }

    static final String BSE = "[{\"scrip_code\":500875,\"short_name\":\"ITC\",\"Ex_date\":\"16 Nov 2026\",\"Purpose\":\"Interim Dividend - Rs. - 6.5000\","
            + "\"RD_Date\":\"16 Nov 2026\",\"exdate\":\"20261116\",\"long_name\":\"ITC Ltd\"},"
            + "{\"scrip_code\":532540,\"short_name\":\"TCS\",\"Ex_date\":\"02 Dec 2026\",\"Purpose\":\"Final Dividend - Rs. - 30.0000\",\"long_name\":\"Tata Consultancy Services Ltd\"},"
            + "{\"scrip_code\":500001,\"short_name\":\"ZZBSEONLY\",\"Ex_date\":\"14 Nov 2026\",\"Purpose\":\"Dividend\",\"long_name\":\"Coal India Ltd.\"},"
            + "{\"scrip_code\":500002,\"short_name\":\"SPLITCO\",\"Ex_date\":\"14 Nov 2026\",\"Purpose\":\"Stock Split\",\"long_name\":\"Split Co Ltd\"},"
            + "{\"scrip_code\":500003,\"short_name\":\"BADDATE\",\"Ex_date\":\"soon\",\"Purpose\":\"Interim Dividend - Rs. - 1.0000\",\"long_name\":\"Bad Date Ltd\"}]";

    static final String SEARCH = "{\"explains\":[],\"count\":3,\"quotes\":[{\"exchange\":\"NYQ\",\"shortname\":\"Infosys Limited\",\"quoteType\":\"EQUITY\",\"symbol\":\"INFY\"},"
            + "{\"exchange\":\"BSE\",\"shortname\":\"ZYDUS WELLNESS LTD.\",\"quoteType\":\"EQUITY\",\"symbol\":\"ZYDUSWELL.BO\",\"longname\":\"Zydus Wellness Limited\"},"
            + "{\"exchange\":\"NSI\",\"shortname\":\"ZYDUS WELLNESS LTD\",\"quoteType\":\"EQUITY\",\"symbol\":\"ZYDUSWELL.NS\",\"longname\":\"Zydus Wellness Limited\"}]}";
}
