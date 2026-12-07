package com.example.voiceassistant.features.shop;

/** Prints what each parser reads from each fixture (run by hand: java ShopDump). */
public final class ShopDump {
    public static void main(String[] a) {
        Object[][] fx = {{Platform.FLIPKART, "fk_poco"}, {Platform.FLIPKART, "fk_agar"}, {Platform.SHOPSY, "sh_poco"}, {Platform.SHOPSY, "sh_agar"},
                {Platform.MEESHO, "me_poco"}, {Platform.MEESHO, "me_agar"}, {Platform.BLINKIT, "bl_milk"}, {Platform.BLINKIT, "bl_rice"},
                {Platform.SWIGGY, "sw_burger"}, {Platform.SWIGGY, "sw_biryani"}, {Platform.ZOMATO, "zo_burger"}, {Platform.DOMINOS, "dm_open"}};
        for (Object[] f : fx) {
            System.out.println("== " + f[1]);
            for (Offer o : Fixtures.parse((Platform) f[0], (String) f[1])) System.out.println("  " + o + " | size=" + o.size + " seller=" + o.seller + " dh=" + o.deliveryHours + " extra=" + o.extra);
        }
    }
}
