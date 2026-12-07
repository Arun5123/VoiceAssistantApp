package com.example.voiceassistant.features.devkit;

import java.util.regex.Pattern;

/**
 * Speech recognition mangles technical words ("get commit", "jason", "sequel", "doctor run", "cube control").
 * {@link #fix} puts the intended word back on an already normalized (lower-case, no punctuation) command,
 * only where the neighbouring words make the intent clear, so "get a coffee" and "see the doctor" are left alone.
 */
public final class Jargon {
    private Jargon() {}

    private static final String GIT_VERBS = "commit|push|pull|clone|checkout|stash|rebase|merge|branch|reset|revert|fetch|diff|blame|bisect|cherry pick|"
            + "cherry-pick|init|log|status|add|tag|remote|squash|amend|ignore|config|command|commands|conflict|conflicts|rebase|reflog|submodule";
    private static final String STRONG_GIT = "commit|push|pull|clone|checkout|stash|rebase|merge|reset|revert|fetch|cherry pick|cherry-pick|branch|"
            + "diff|blame|squash|amend|reflog";
    private static final String DOCKER_WORDS = "run|ps|compose|build|image|images|container|containers|file|command|commands|exec|logs|pull|push|"
            + "volume|volumes|network|stop|start|prune|hub|swarm|login";

    private static final Object[][] RULES = {
            {Pattern.compile("\\b(?:get|kit|gate|good)(?= (?:" + STRONG_GIT + ")\\b)"), "git"},
            {Pattern.compile("\\bget(?= (?:" + GIT_VERBS + ")\\b)"), "git"},
            {Pattern.compile("\\bget hub\\b"), "github"},
            {Pattern.compile("\\bgit hub\\b"), "github"},
            {Pattern.compile("\\bgit lab\\b"), "gitlab"},
            {Pattern.compile("\\b(?:jason|jayson|j son|jay son)\\b"), "json"},
            {Pattern.compile("\\b(?:sequel|see quel|s q l|ess queue el|squeal)\\b"), "sql"},
            {Pattern.compile("\\bmy sequel\\b"), "mysql"},
            {Pattern.compile("\\bmy sql\\b"), "mysql"},
            {Pattern.compile("\\bpost gress(?: sql| queue el)?\\b"), "postgres"},
            {Pattern.compile("\\bpostgre sql\\b"), "postgres"},
            {Pattern.compile("\\b(?:doctor|dock her|docker's|darker)(?= (?:" + DOCKER_WORDS + ")\\b)"), "docker"},
            {Pattern.compile("\\b(?:cube control|cube ctl|cube cuddle|cube cut l|kube control|kube ctl|cube c t l)\\b"), "kubectl"},
            {Pattern.compile("\\b(?:engine x|engine ex)\\b"), "nginx"},
            {Pattern.compile("\\b(?:a d b|a db|adb's|adp)(?= (?:command|commands|shell|install|devices|logcat|push|pull|reverse|forward|reboot|connect|screenshot)\\b)"), "adb"},
            {Pattern.compile("\\bch mod\\b"), "chmod"},
            {Pattern.compile("\\bch own\\b"), "chown"},
            {Pattern.compile("\\bcron tab\\b"), "crontab"},
            {Pattern.compile("\\b(?:reg ex|reg x|regular expression|regular expressions|rejects|reg exp)\\b"), "regex"},
            {Pattern.compile("\\bs s h\\b"), "ssh"},
            {Pattern.compile("\\bh t t p s?\\b"), "http"},
            {Pattern.compile("\\bjava script\\b"), "javascript"},
            {Pattern.compile("\\bnode j s\\b"), "nodejs"},
            {Pattern.compile("\\bmaven's\\b"), "maven"},
            {Pattern.compile("\\bo f biz\\b"), "ofbiz"},
            {Pattern.compile("\\b(?:oh biz|of biz|ofbiz's)\\b"), "ofbiz"},
            {Pattern.compile("\\bu r l\\b"), "url"},
            {Pattern.compile("\\bbase 64\\b"), "base64"},
            {Pattern.compile("\\bbase sixty four\\b"), "base64"},
            {Pattern.compile("\\b(?:big oh|big o of|bigo)\\b"), "big o"},
            {Pattern.compile("\\bstack over flow\\b"), "stack overflow"},
            {Pattern.compile("\\bstackoverflow\\b"), "stack overflow"},
            {Pattern.compile("\\bnpm's\\b"), "npm"},
            {Pattern.compile("\\bgrap\\b"), "grep"},
            {Pattern.compile("\\bsue do\\b"), "sudo"},
    };

    private static final String[][] NUMBER_WORDS = {
            {"five hundred and two", "502"}, {"five oh two", "502"}, {"five zero two", "502"},
            {"five oh three", "503"}, {"five zero three", "503"}, {"five hundred and three", "503"},
            {"five hundred and four", "504"}, {"five oh four", "504"}, {"five zero four", "504"},
            {"five hundred", "500"}, {"four oh four", "404"}, {"four zero four", "404"}, {"four hundred and four", "404"},
            {"four oh one", "401"}, {"four zero one", "401"}, {"four hundred and one", "401"},
            {"four oh three", "403"}, {"four zero three", "403"}, {"four hundred and three", "403"},
            {"four hundred and nine", "409"}, {"four oh nine", "409"}, {"four twenty nine", "429"},
            {"four hundred and twenty nine", "429"}, {"four eighteen", "418"}, {"four hundred and eighteen", "418"},
            {"three oh one", "301"}, {"three oh two", "302"}, {"three oh four", "304"},
            {"two oh one", "201"}, {"two oh four", "204"}, {"two hundred", "200"},
    };

    public static String fix(String command) {
        if (command == null) return "";
        String t = " " + command + " ";
        for (Object[] r : RULES) t = ((Pattern) r[0]).matcher(t).replaceAll((String) r[1]);
        // "http five oh two", "status code four oh four", "error five hundred and two"
        if (t.matches(".*\\b(?:http|status|error|code|response)\\b.*")) {
            for (String[] n : NUMBER_WORDS) t = t.replace(" " + n[0] + " ", " " + n[1] + " ");
        }
        return t.replaceAll("\\s+", " ").trim();
    }
}
