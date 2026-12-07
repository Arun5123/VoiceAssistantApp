package com.example.voiceassistant.features.shop;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** Whether a product query is something Blinkit sells (groceries), so a compare also asks Blinkit. Pure Java. */
public final class GroceryWords {
    private GroceryWords() {}

    private static final Set<String> WORDS = new HashSet<>(Arrays.asList("rice", "atta", "flour", "maida", "dal", "dhal", "oil", "ghee", "butter", "milk", "curd",
            "yogurt", "paneer", "cheese", "egg", "eggs", "bread", "sugar", "salt", "tea", "coffee", "biscuit", "biscuits", "chips", "noodles", "pasta", "sauce",
            "ketchup", "jam", "honey", "onion", "onions", "tomato", "tomatoes", "potato", "potatoes", "vegetables", "fruits", "banana", "apple", "mango", "ginger",
            "garlic", "masala", "spices", "turmeric", "chilli", "pepper", "jaggery", "soap", "shampoo", "detergent", "toothpaste", "agarbatti", "incense", "dhoop",
            "juice", "water", "cola", "snacks", "chocolate", "cereal", "oats", "coriander", "coconut", "tissue", "groceries", "grocery", "pulses", "idli", "dosa"));

    public static boolean looksGrocery(String query) {
        if (query == null) return false;
        for (String w : query.toLowerCase(Locale.ROOT).split("[^a-z]+")) if (WORDS.contains(w)) return true;
        return false;
    }
}
