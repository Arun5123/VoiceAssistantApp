package com.example.voiceassistant.features.devkit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class CheatSheetTest {
    private static CheatSheet.Hit hit(String q) {
        CheatSheet.Hit h = CheatSheet.lookup(q);
        assertNotNull("'" + q + "' should be answered", h);
        return h;
    }

    private static void code(String q, String expected) {
        assertEquals("'" + q + "'", expected, hit(q).code);
    }

    @Test
    public void gitCommands() {
        code("git command to undo last commit", "git reset --soft HEAD~1");
        code("how do i undo the last commit in git", "git reset --soft HEAD~1");
        code("git command to undo last commit and discard changes", "git reset --hard HEAD~1");
        code("get command to undo last commit", "git reset --soft HEAD~1");
        code("get commit command to change the commit message", "git commit --amend -m \"new message\"");
        code("how to stash changes in git", "git stash");
        code("how to get my stash back in git", "git stash pop");
        code("git command to create a new branch", "git switch -c <branch-name>");
        code("git command to delete a remote branch", "git push origin --delete <branch-name>");
        code("git command to see the history as a graph", "git log --oneline --graph --decorate");
        code("how do i force push safely in git", "git push --force-with-lease");
        code("git command to recover a lost commit", "git reflog");
        code("git command to squash the last three commits", "git rebase -i HEAD~3");
        code("how do i abort a rebase in git", "git rebase --abort");
        code("git command to cherry pick a commit", "git cherry-pick <commit>");
    }

    @Test
    public void otherTools() {
        code("docker command to list containers", "docker ps");
        code("doctor run command", "docker run -d -p 8080:80 --name web nginx");
        code("docker command to see logs of a container", "docker logs -f <container>");
        code("docker command to get a shell inside a container", "docker exec -it <container> sh");
        code("docker compose up command", "docker compose up -d");
        code("cube control command to list pods", "kubectl get pods");
        code("kubectl command to restart a deployment", "kubectl rollout restart deployment <name>");
        code("linux command to find a file", "find . -name \"*.log\"");
        code("linux command to check disk space", "df -h");
        code("linux command to see who is using port 8080", "lsof -i :8080");
        code("linux command to follow a log file", "tail -f app.log");
        code("linux command to extract a tar gz", "tar -xzf archive.tar.gz");
        code("adb command to install an apk", "adb install -r app.apk");
        code("a d b command to take a screenshot", "adb exec-out screencap -p > screen.png");
        code("adb command to clear app data", "adb shell pm clear com.example.app");
        code("adb command to show logs", "adb logcat");
        code("sequel syntax for a left join", "SELECT a.*, b.* FROM a LEFT JOIN b ON a.id = b.a_id;");
        code("sql query to find duplicates", "SELECT col, COUNT(*) FROM t GROUP BY col HAVING COUNT(*) > 1;");
        code("sql query for second highest salary", "SELECT MAX(salary) FROM emp WHERE salary < (SELECT MAX(salary) FROM emp);");
        code("sql syntax to create an index", "CREATE INDEX idx_name ON t (col);");
        code("regex for digits", "\\d+");
        code("reg ex for an email", "[\\w.+-]+@[\\w-]+\\.[\\w.-]+");
        code("regular expression for indian phone number", "[6-9]\\d{9}");
        code("java snippet to read a file", "List<String> lines = Files.readAllLines(Path.of(\"a.txt\"));");
        code("java code to sort a list of objects", "list.sort(Comparator.comparing(Person::getName));");
        code("maven command to build", "mvn clean install");
        code("ofbiz snippet to find one record by primary key", "GenericValue product = delegator.findOne(\"Product\", UtilMisc.toMap(\"productId\", id), false);");
        code("ofbiz snippet to run a service", "Map<String, Object> result = dispatcher.runSync(\"serviceName\", context);");
        code("ofbiz command to start the server", "./gradlew ofbiz");
        code("of biz entity query example", "EntityQuery.use(delegator).from(\"Product\").where(\"productTypeId\", \"FINISHED_GOOD\").queryList();");
    }

    @Test
    public void httpCodes() {
        assertTrue(hit("what is http 502").say.en.startsWith("HTTP 502 is Bad Gateway."));
        assertTrue(hit("what does http 404 mean").say.en.contains("Not Found"));
        assertTrue(hit("http status 418").say.en.contains("teapot"));
        assertTrue(hit("what does error 429 mean").say.en.contains("rate limited"));
        assertTrue(hit("what does 503 mean").say.en.contains("Service Unavailable"));
        assertTrue(hit("http five oh two").say.en.contains("Bad Gateway"));
        assertTrue(hit("what is a 4xx status code").say.en.contains("client error"));
        assertTrue(hit("http status 599").say.en.contains("server error"));
        assertTrue(hit("what is http 401 versus 403").say.en.contains("Unauthorized"));
        assertTrue(hit("http 502").say.ta.contains("Bad Gateway"));
        for (int code : CheatSheet.httpCodes().keySet()) assertTrue("code " + code, hit("what is http " + code).say.en.startsWith("HTTP " + code + " is "));
    }

    @Test
    public void ports() {
        assertEquals("Postgres is wrong", "PostgreSQL uses port 5432 by default.", hit("what port does postgres use").say.en);
        assertEquals("MySQL uses port 3306 by default.", hit("default port of mysql").say.en);
        assertEquals("Redis uses port 6379 by default.", hit("which port does redis run on").say.en);
        assertEquals("Port 443 is HTTPS.", hit("what runs on port 443").say.en);
        assertTrue(hit("ofbiz default port").say.en.contains("8443"));
        assertEquals("SSH uses port 22 by default.", hit("ssh port number").say.en);
        assertNull(CheatSheet.lookup("what is the port wine"));
        assertNull(CheatSheet.lookup("open port 5432 on the router"));
    }

    @Test
    public void bigO() {
        assertTrue(hit("big o of binary search").say.en.contains("log n"));
        assertTrue(hit("time complexity of quicksort").say.en.contains("n squared"));
        assertTrue(hit("what is the complexity of merge sort").say.en.contains("n log n"));
        assertTrue(hit("time complexity of hash map get").say.en.contains("O of 1"));
        assertTrue(hit("big o of bubble sort").say.en.contains("n squared"));
        assertTrue(hit("big oh of linear search").say.en.contains("O of n"));
    }

    @Test
    public void notOurs() {
        assertNull(CheatSheet.lookup("what is docker"));
        assertNull(CheatSheet.lookup("what is a branch"));
        assertNull(CheatSheet.lookup("how do i make tea"));
        assertNull(CheatSheet.lookup("what is the time"));
        assertNull(CheatSheet.lookup("tell me about java the island"));
        assertNull(CheatSheet.lookup("play some songs"));
    }

    @Test
    public void unknownCommandOnKnownTopicIsSaidHonestly() {
        assertSame(CheatSheet.NOT_FOUND, CheatSheet.lookup("git command to knit a sweater"));
        assertSame(CheatSheet.NOT_FOUND, CheatSheet.lookup("docker command to bake bread"));
    }

    @Test
    public void spokenFormIsReadable() {
        assertEquals("git reset dash dash soft head tilde 1", Speak.lowerHead(Speak.code("git reset --soft HEAD~1")));
        assertEquals("ps aux pipe grep java", Speak.code("ps aux | grep java"));
        assertEquals("adb exec dash out screencap dash p into screen dot png", Speak.code("adb exec-out screencap -p > screen.png"));
        assertEquals("find dot dash name star dot log", Speak.code("find . -name \"*.log\""));
        assertEquals("git switch dash c the branch name", Speak.code("git switch -c <branch-name>"));
        assertEquals("backslash d plus", Speak.code("\\d+"));
        assertEquals("kill dash 9 the pid", Speak.code("kill -9 <pid>"));
        assertEquals("a dot b", Speak.code("a.b"));
        assertEquals("docker ps dash a", Speak.code("docker ps -a"));
    }

    /** Every entry can be reached by its own wording, and the answer is spoken and written correctly. */
    @Test
    public void everyEntryIsReachable() {
        List<String> problems = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (CheatData.Entry e : CheatSheet.entries()) {
            if (!seen.add(e.topic + "|" + e.code)) problems.add("duplicate entry " + e.code);
            if (e.en.trim().isEmpty() || e.ta.trim().isEmpty() || e.code.trim().isEmpty()) problems.add("empty text in " + e.code);
            if (e.en.contains("sir") && e.en.matches(".*\\bsir\\b.*")) problems.add("sir in " + e.code);
            String longest = null;
            for (String alt : e.keys.split("\\|")) if (longest == null || alt.split("\\+").length > longest.split("\\+").length) longest = alt;
            String q = e.topic + " command to " + longest.replace('+', ' ');
            CheatSheet.Hit h;
            try {
                h = CheatSheet.lookup(q);
            } catch (RuntimeException ex) {
                problems.add(q + " threw " + ex);
                continue;
            }
            if (h == null || h == CheatSheet.NOT_FOUND) {
                problems.add("'" + q + "' not answered (entry " + e.code + ")");
            } else if (!h.code.isEmpty() && !h.code.equals(e.code)) {
                // allowed only when the other entry is the same topic: ambiguity is reported for review
                problems.add("'" + q + "' gave " + h.code + " not " + e.code);
            }
        }
        if (!problems.isEmpty()) throw new AssertionError(problems.size() + " cheat problems:\n" + String.join("\n", problems));
    }
}
