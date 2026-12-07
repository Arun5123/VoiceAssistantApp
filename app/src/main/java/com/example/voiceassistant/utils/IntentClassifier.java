package com.example.voiceassistant.utils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class IntentClassifier {
    public static float stringSimilarity(String s1, String s2) {
        if (s1 == null || s2 == null) return 0.0f;
        String a = s1.toLowerCase(Locale.getDefault()).trim();
        String b = s2.toLowerCase(Locale.getDefault()).trim();
        if (a.equals(b)) return 1.0f;
        if (a.isEmpty() || b.isEmpty()) return 0.0f;
        int[][] dp = new int[a.length()+1][b.length()+1];
        for (int i=0; i<=a.length(); i++) dp[i][0]=i;
        for (int j=0; j<=b.length(); j++) dp[0][j]=j;
        for (int i=1; i<=a.length(); i++) for (int j=1; j<=b.length(); j++) {
            int cost = (a.charAt(i-1)==b.charAt(j-1))?0:1;
            dp[i][j] = Math.min(Math.min(dp[i-1][j]+1, dp[i][j-1]+1), dp[i-1][j-1]+cost);
        }
        int maxLen = Math.max(a.length(), b.length());
        return maxLen==0 ? 1.0f : (1.0f - (float)dp[a.length()][b.length()]/maxLen);
    }
    public List<Map<String,Object>> getSupportedCommands() {
        List<Map<String,Object>> cmds = new ArrayList<>();
        add(cmds,"Call","Call [Name]","Phone call to a contact");
        add(cmds,"SMS","Send SMS to [Name]","Send a text message");
        add(cmds,"Open App","Open [App]","Launch installed app");
        add(cmds,"Flashlight","Torch on/off","Toggle flashlight");
        add(cmds,"Battery","Battery status","Check battery percentage");
        add(cmds,"Time","Current time","Speak current time");
        add(cmds,"Date","Today's date","Speak current date");
        add(cmds,"Search","Search [q]","Web search with voice readout");
        add(cmds,"Browse","Browse [url]","Open website");
        add(cmds,"Email","Check Gmail & Outlook","Check emails");
        add(cmds,"Settings","Wifi/Bluetooth/Alarm","Open system settings");
        add(cmds,"Volume","Volume up/down","Adjust volume");
        return cmds;
    }
    private void add(List<Map<String,Object>> l, String cat, String ex, String desc) {
        Map<String,Object> c = new HashMap<>(); c.put("category",cat); c.put("example",ex); c.put("description",desc); l.add(c);
    }
}
