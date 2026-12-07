package com.example.voiceassistant.features.health;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class BmiTest {
    @Test
    public void metric() {
        Bmi.Input in = Bmi.parse("calculate my bmi i am 70 kg and 175 cm");
        assertEquals(70, in.weightKg, 0.001);
        assertEquals(175, in.heightCm, 0.001);
        assertEquals(22.9, Bmi.rounded(Bmi.value(70, 175)), 0.001);
        assertEquals(Bmi.Category.NORMAL, Bmi.category(Bmi.value(70, 175)));
        assertEquals(175, Bmi.parse("bmi 70 kg 1.75 m").heightCm, 0.001);
    }

    @Test
    public void feetAndInches() {
        assertEquals(175.26, Bmi.parse("my bmi 70 kg 5 feet 9 inches").heightCm, 0.01);
        assertEquals(175.26, Bmi.parse("my bmi 70 kg 5 foot 9").heightCm, 0.01);
        assertEquals(175.26, Bmi.parse("my bmi 70 kg 5'9").heightCm, 0.01);
        assertEquals(175.26, Bmi.parse("my bmi 70 kg 5.9 feet").heightCm, 0.01);
        assertEquals(152.4, Bmi.parse("my bmi 50 kg 5 feet").heightCm, 0.01);
        assertEquals(180.34, Bmi.parse("bmi seventy two kilos five feet eleven inches").heightCm, 0.01);
        assertEquals(72, Bmi.parse("bmi seventy two kilos five feet eleven inches").weightKg, 0.001);
    }

    @Test
    public void otherForms() {
        assertEquals(154.2, Bmi.parse("bmi 340 pounds").weightKg, 0.1);
        assertEquals(65, Bmi.parse("i weigh 65 and my height is 160").weightKg, 0.001);
        assertEquals(160, Bmi.parse("i weigh 65 and my height is 160").heightCm, 0.001);
        assertEquals(175.26, Bmi.parse("height 5.9").heightCm, 0.01);
        assertEquals(175, Bmi.parse("one hundred and seventy five cm").heightCm, 0.001);
        assertFalse(Bmi.parse("what is my bmi").hasWeight());
        assertFalse(Bmi.parse("what is my bmi").hasHeight());
        assertFalse(Bmi.parse("bmi 7 kg").hasWeight());
    }

    @Test
    public void indianCategories() {
        assertEquals(Bmi.Category.UNDERWEIGHT, Bmi.category(18.4));
        assertEquals(Bmi.Category.NORMAL, Bmi.category(18.5));
        assertEquals(Bmi.Category.NORMAL, Bmi.category(22.94));
        assertEquals(Bmi.Category.OVERWEIGHT, Bmi.category(23.0));
        assertEquals(Bmi.Category.OVERWEIGHT, Bmi.category(24.9));
        assertEquals(Bmi.Category.OBESE, Bmi.category(25.0));
        long[] r = Bmi.healthyRangeKg(175);
        assertEquals(57, r[0]);
        assertEquals(70, r[1]);
        String en = Bmi.reply(80, 175, false);
        assertTrue(en, en.contains("26.1") && en.contains("obese") && en.contains("57 to 70"));
        assertTrue(Bmi.reply(70, 175, true).contains("22.9"));
    }

    @Test
    public void numberWords() {
        assertEquals("75 kg", NumberWords.toDigits("seventy five kg"));
        assertEquals("5 feet 9 inches", NumberWords.toDigits("five feet nine inches"));
        assertEquals("20 20 20", NumberWords.toDigits("twenty twenty twenty"));
        assertEquals("i am 175 cm and 70 kg", NumberWords.toDigits("i am one hundred seventy five cm and seventy kg"));
        assertEquals("rock and roll", NumberWords.toDigits("rock and roll"));
    }
}
