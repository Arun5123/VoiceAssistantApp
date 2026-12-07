package com.example.voiceassistant.features.devkit;

import java.util.ArrayList;
import java.util.List;

/**
 * The offline cheat-sheet: only entries that are standard and stable. Each entry has the exact text
 * ({@code code}), a plain explanation in English and Tamil, and keyword alternatives: an alternative
 * like "undo+commit" matches when every word of it is in the question (any order, light stemming).
 * Teach-yourself rule: when unsure about an entry, leave it out.
 */
final class CheatData {
    private CheatData() {}

    static final class Entry {
        final String topic;
        final String keys;
        final String code;
        final String en;
        final String ta;

        Entry(String topic, String keys, String code, String en, String ta) {
            this.topic = topic;
            this.keys = keys;
            this.code = code;
            this.en = en;
            this.ta = ta;
        }
    }

    static final List<Entry> ALL = new ArrayList<>();

    private static void e(String topic, String keys, String code, String en, String ta) {
        ALL.add(new Entry(topic, keys, code, en, ta));
    }

    static {
        // ------------------------------------------------------------------ git
        e("git", "undo+commit+keep|uncommit+keep|undo+last+commit|undo+commit|reset+soft|uncommit|remove+last+commit|delete+last+commit",
                "git reset --soft HEAD~1",
                "Undoes the last commit but keeps your changes staged. Use reset hard instead to throw the changes away.",
                "கடைசி commit-ஐ நீக்கும், ஆனால் மாற்றங்கள் staged-ஆக இருக்கும். மாற்றங்களையும் அழிக்க reset hard பயன்படுத்துங்கள்.");
        e("git", "reset+hard|discard+last+commit|throw+away+commit|undo+commit+discard|undo+last+commit+discard|undo+last+commit+throw+away|undo+last+commit+hard|undo+commit+hard",
                "git reset --hard HEAD~1",
                "Removes the last commit and throws its changes away. This cannot be undone easily, so be careful.",
                "கடைசி commit-ஐயும் அதன் மாற்றங்களையும் அழிக்கும். எளிதில் திரும்பப் பெற முடியாது, கவனம்.");
        e("git", "revert+commit|undo+pushed|undo+public|revert",
                "git revert <commit>",
                "Makes a new commit that cancels an earlier one. Safe for commits you already pushed.",
                "முன்பு செய்த commit-ஐ ரத்து செய்யும் புதிய commit உருவாக்கும். ஏற்கனவே push செய்தவற்றுக்கு பாதுகாப்பானது.");
        e("git", "amend|change+commit+message|edit+commit+message|fix+commit+message|rename+commit",
                "git commit --amend -m \"new message\"",
                "Rewrites the last commit message. Do not do this after pushing, unless you are the only one on the branch.",
                "கடைசி commit செய்தியை மாற்றும். push செய்த பிறகு, நீங்கள் மட்டுமே அந்த branch-ஐப் பயன்படுத்தினால் தவிர செய்யாதீர்கள்.");
        e("git", "unstage|remove+from+staging|undo+add|undo+git+add|staged+file",
                "git restore --staged <file>",
                "Takes a file out of the staging area and keeps your edits.",
                "ஒரு file-ஐ staging-இலிருந்து எடுக்கும், உங்கள் மாற்றங்கள் அப்படியே இருக்கும்.");
        e("git", "discard+changes|undo+changes|revert+file|restore+file|discard+file|throw+away+changes",
                "git restore <file>",
                "Throws away your uncommitted edits in that file.",
                "அந்த file-இல் commit செய்யாத மாற்றங்களை அழிக்கும்.");
        e("git", "new+branch|create+branch|make+branch|checkout+new+branch",
                "git switch -c <branch-name>",
                "Creates a new branch and switches to it. The older way is git checkout dash b.",
                "புதிய branch உருவாக்கி அதற்கு மாறும். பழைய வழி git checkout -b.");
        e("git", "switch+branch|change+branch|checkout+branch|go+to+branch",
                "git switch <branch-name>",
                "Switches to an existing branch.",
                "ஏற்கனவே உள்ள branch-க்கு மாறும்.");
        e("git", "delete+local+branch|delete+branch|remove+branch",
                "git branch -d <branch-name>",
                "Deletes a merged local branch. Use capital D to force it.",
                "merge ஆன local branch-ஐ நீக்கும். கட்டாயப்படுத்த பெரிய D பயன்படுத்துங்கள்.");
        e("git", "delete+remote+branch|remove+remote+branch",
                "git push origin --delete <branch-name>",
                "Deletes the branch on the remote.",
                "remote-இல் உள்ள branch-ஐ நீக்கும்.");
        e("git", "rename+branch",
                "git branch -m <new-name>",
                "Renames the branch you are on.",
                "நீங்கள் இருக்கும் branch-இன் பெயரை மாற்றும்.");
        e("git", "stash+pop|apply+stash|restore+stash|stash+apply|get+stash",
                "git stash pop",
                "Brings back the changes you stashed and removes them from the stash list.",
                "stash செய்த மாற்றங்களைத் திரும்பக் கொண்டுவந்து stash பட்டியலிலிருந்து நீக்கும்.");
        e("git", "stash+list|list+stash|show+stash",
                "git stash list",
                "Lists everything in your stash.",
                "stash-இல் உள்ள அனைத்தையும் காட்டும்.");
        e("git", "stash|save+changes+temporarily|shelve|park+changes",
                "git stash",
                "Puts your uncommitted changes aside so you can switch branches. Bring them back with git stash pop.",
                "commit செய்யாத மாற்றங்களை ஒதுக்கி வைக்கும். திரும்பப் பெற git stash pop.");
        e("git", "abort+merge|cancel+merge|stop+merge|undo+merge",
                "git merge --abort",
                "Stops a merge that has conflicts and goes back to how things were.",
                "conflict உள்ள merge-ஐ நிறுத்தி முந்தைய நிலைக்குத் திரும்பும்.");
        e("git", "abort+rebase|cancel+rebase|stop+rebase|undo+rebase",
                "git rebase --abort",
                "Stops a rebase in progress and goes back to how things were.",
                "நடக்கும் rebase-ஐ நிறுத்தி முந்தைய நிலைக்குத் திரும்பும்.");
        e("git", "merge+branch|merge",
                "git merge <branch-name>",
                "Merges that branch into the one you are on.",
                "அந்த branch-ஐ நீங்கள் இருக்கும் branch-உடன் இணைக்கும்.");
        e("git", "squash|combine+commits|merge+commits|last+three+commits|interactive+rebase",
                "git rebase -i HEAD~3",
                "Opens an editor to squash or reword the last three commits. Change the number for more commits.",
                "கடைசி மூன்று commit-களை இணைக்க அல்லது மாற்ற editor-ஐத் திறக்கும். எண்ணை மாற்றலாம்.");
        e("git", "rebase",
                "git rebase main",
                "Replays your branch's commits on top of main.",
                "உங்கள் branch commit-களை main-இன் மேல் மீண்டும் அமைக்கும்.");
        e("git", "cherry+pick|cherrypick|copy+commit|pick+commit",
                "git cherry-pick <commit>",
                "Copies one commit from another branch onto the one you are on.",
                "வேறு branch-இலிருந்து ஒரு commit-ஐ இங்கே நகலெடுக்கும்.");
        e("git", "log+one+line|short+log|compact+log|log+graph|history+graph|commit+history|git+log",
                "git log --oneline --graph --decorate",
                "Shows the history one line per commit, with the branch graph.",
                "ஒவ்வொரு commit-க்கும் ஒரு வரியில், branch வரைபடத்துடன் வரலாற்றைக் காட்டும்.");
        e("git", "diff+staged|staged+diff|diff+cached|see+staged|show+staged",
                "git diff --staged",
                "Shows what you have staged for the next commit.",
                "அடுத்த commit-க்கு staged செய்தவற்றைக் காட்டும்.");
        e("git", "diff|see+changes|show+changes|what+changed",
                "git diff",
                "Shows your unstaged changes.",
                "staged செய்யாத மாற்றங்களைக் காட்டும்.");
        e("git", "status|working+tree|which+files+changed",
                "git status",
                "Shows which files are changed, staged or untracked.",
                "எந்த file-கள் மாறியுள்ளன, staged அல்லது untracked என்பதைக் காட்டும்.");
        e("git", "clone|download+repo|copy+repo",
                "git clone <url>",
                "Copies a remote repository to your machine.",
                "remote repository-ஐ உங்கள் கணினியில் நகலெடுக்கும்.");
        e("git", "pull+rebase|pull+without+merge+commit",
                "git pull --rebase",
                "Fetches and replays your local commits on top, so there is no extra merge commit.",
                "fetch செய்து உங்கள் commit-களை மேலே வைக்கும், கூடுதல் merge commit இருக்காது.");
        e("git", "force+push|safe+force|push+force",
                "git push --force-with-lease",
                "A safer force push: it refuses if someone else pushed in the meantime.",
                "பாதுகாப்பான force push: இடையில் வேறொருவர் push செய்திருந்தால் மறுக்கும்.");
        e("git", "set+upstream|push+new+branch|first+push|push+branch|publish+branch",
                "git push -u origin <branch-name>",
                "Pushes the branch and remembers it, so later pushes need no extra words.",
                "branch-ஐ push செய்து நினைவில் வைக்கும், அடுத்த push-க்கு கூடுதல் சொற்கள் தேவையில்லை.");
        e("git", "blame|who+changed|who+wrote+this+line|who+edited",
                "git blame <file>",
                "Shows who last changed each line of a file.",
                "file-இன் ஒவ்வொரு வரியையும் கடைசியாக மாற்றியவரைக் காட்டும்.");
        e("git", "bisect|find+bug+commit|which+commit+broke",
                "git bisect start",
                "Starts a binary search for the commit that broke things. Then mark commits good or bad.",
                "பிழையை உண்டாக்கிய commit-ஐத் தேட binary search தொடங்கும். பிறகு commit-களை good அல்லது bad என குறிக்கவும்.");
        e("git", "clean+untracked|delete+untracked|remove+untracked",
                "git clean -fd",
                "Deletes untracked files and folders. Run it with dash n first to see what would go.",
                "untracked file-கள், folder-களை நீக்கும். முதலில் -n உடன் ஓட்டி எவை போகும் என்று பாருங்கள்.");
        e("git", "list+remotes|show+remotes|remote+url|remote",
                "git remote -v",
                "Lists the remotes and their URLs.",
                "remote-களையும் அவற்றின் URL-களையும் காட்டும்.");
        e("git", "tag+release|create+tag|make+tag|tag",
                "git tag v1.0.0",
                "Marks the current commit with a tag. Send tags with git push --tags.",
                "இப்போதைய commit-க்கு tag இடும். tag-களை அனுப்ப git push --tags.");
        e("git", "reflog|recover+lost|lost+commit|recover+deleted+commit|deleted+branch+recover",
                "git reflog",
                "Lists where HEAD has been, so you can find and recover a lost commit.",
                "HEAD இருந்த இடங்களைக் காட்டும், தொலைந்த commit-ஐக் கண்டுபிடிக்க உதவும்.");
        e("git", "ignore+tracked|stop+tracking|untrack|remove+from+git+keep+file",
                "git rm --cached <file>",
                "Stops tracking a file but keeps it on disk. Add it to gitignore too.",
                "file-ஐ track செய்வதை நிறுத்தும், disk-இல் அப்படியே இருக்கும். gitignore-இலும் சேர்க்கவும்.");
        e("git", "show+commit|commit+details|see+commit",
                "git show <commit>",
                "Shows one commit with its changes.",
                "ஒரு commit-ஐயும் அதன் மாற்றங்களையும் காட்டும்.");
        e("git", "set+name|set+user|config+user|git+config|configure+name",
                "git config --global user.name \"Your Name\"",
                "Sets the name used on your commits. The same with user dot email sets your email.",
                "உங்கள் commit-களில் வரும் பெயரை அமைக்கும். user.email மூலம் மின்னஞ்சலை அமைக்கலாம்.");
        e("git", "fetch|prune+branches|update+remote",
                "git fetch --all --prune",
                "Gets the latest from every remote and drops branches that no longer exist there. It does not change your files.",
                "எல்லா remote-களிலிருந்தும் புதியவற்றைப் பெறும். உங்கள் file-களை மாற்றாது.");
        e("git", "init|start+repo|new+repo|create+repo",
                "git init",
                "Starts a new repository in the current folder.",
                "இப்போதைய folder-இல் புதிய repository தொடங்கும்.");
        e("git", "conflict|resolve+conflict|fix+conflict|merge+conflict",
                "git add <file>",
                "Open the file, fix the lines between the conflict markers, then git add the file, and finish with git merge --continue or git rebase --continue.",
                "file-ஐத் திறந்து conflict குறிகளுக்கு இடையிலான வரிகளைச் சரிசெய்து, git add செய்து, git merge --continue அல்லது git rebase --continue மூலம் முடிக்கவும்.");

        // ------------------------------------------------------------------ linux
        e("linux", "find+file|search+file|locate+file|find+name",
                "find . -name \"*.log\"",
                "Finds files by name under the current folder. Change the pattern as you need.",
                "இப்போதைய folder-இல் பெயரின்படி file-களைத் தேடும். pattern-ஐ மாற்றிக்கொள்ளலாம்.");
        e("linux", "search+text|grep+recursive|find+text|search+inside|find+string+in+files",
                "grep -rn \"text\" .",
                "Searches for the text inside all files under the current folder, with line numbers.",
                "இப்போதைய folder-இல் உள்ள எல்லா file-களிலும் அந்த text-ஐ வரி எண்களுடன் தேடும்.");
        e("linux", "disk+space|free+space|disk+usage+total|check+disk",
                "df -h",
                "Shows free and used space on each disk in readable sizes.",
                "ஒவ்வொரு disk-இலும் காலி மற்றும் பயன்படுத்திய இடத்தைக் காட்டும்.");
        e("linux", "folder+size|directory+size|size+of+folder|biggest+folders",
                "du -sh *",
                "Shows the size of each item in the current folder.",
                "இப்போதைய folder-இல் ஒவ்வொன்றின் அளவையும் காட்டும்.");
        e("linux", "list+processes|find+process|running+processes|process+list",
                "ps aux | grep java",
                "Lists running processes and picks the ones with java in them. Change java to what you need.",
                "ஓடும் process-களைக் காட்டி java உள்ளவற்றைத் தேர்ந்தெடுக்கும்.");
        e("linux", "kill+process|stop+process|force+kill|terminate+process",
                "kill -9 <pid>",
                "Force kills a process by its id. Try plain kill first.",
                "process id மூலம் அதை வலுக்கட்டாயமாக நிறுத்தும். முதலில் சாதாரண kill முயற்சிக்கவும்.");
        e("linux", "port+in+use|who+is+using+port|what+is+using+port|find+process+on+port|check+port",
                "lsof -i :8080",
                "Shows which process is using port 8080. Change the number to your port.",
                "8080 போர்ட்டை எந்த process பயன்படுத்துகிறது என்று காட்டும். எண்ணை மாற்றிக்கொள்ளலாம்.");
        e("linux", "tail+log|follow+log|watch+log|live+log|tail",
                "tail -f app.log",
                "Shows new lines of a log file as they arrive.",
                "log file-இல் புதிய வரிகள் வரும்போதே காட்டும்.");
        e("linux", "make+executable|executable|run+script|chmod+x|permission+script",
                "chmod +x script.sh",
                "Makes a script executable, so you can run it with dot slash script dot sh.",
                "script-ஐ இயக்கக்கூடியதாக்கும்.");
        e("linux", "permissions|chmod+755|chmod|file+permission",
                "chmod 755 file",
                "Owner can read, write and run; everyone else can read and run.",
                "உரிமையாளர் படிக்க, எழுத, இயக்க முடியும்; மற்றவர்கள் படிக்க, இயக்க மட்டும்.");
        e("linux", "change+owner|chown|owner+file",
                "chown user:group file",
                "Changes the owner and group of a file.",
                "file-இன் உரிமையாளரையும் குழுவையும் மாற்றும்.");
        e("linux", "ssh+server|connect+server|remote+login|ssh",
                "ssh user@host",
                "Logs in to a remote machine.",
                "தொலைவில் உள்ள கணினியில் உள்நுழையும்.");
        e("linux", "copy+to+server|scp|upload+file+server|copy+file+remote",
                "scp file user@host:/path",
                "Copies a file to a remote machine over ssh.",
                "ssh மூலம் file-ஐ தொலைவில் உள்ள கணினிக்கு நகலெடுக்கும்.");
        e("linux", "compress+folder|create+tar|tar+gz|zip+folder|archive+folder|tar+create",
                "tar -czf archive.tar.gz folder",
                "Packs a folder into a compressed tar file.",
                "folder-ஐ சுருக்கப்பட்ட tar file-ஆக்கும்.");
        e("linux", "extract+tar+gz|extract+gz|unpack+tar|unpack+archive|extract+tar|untar|unzip+tar|extract+archive|tar+extract|open+tar",
                "tar -xzf archive.tar.gz",
                "Unpacks a tar dot gz file into the current folder.",
                "tar.gz file-ஐ இப்போதைய folder-இல் பிரித்தெடுக்கும்.");
        e("linux", "post+json|curl+post|send+json|curl+json",
                "curl -X POST -H \"Content-Type: application/json\" -d '{\"a\":1}' http://localhost:8080/api",
                "Sends a JSON body with a POST request. Change the URL and the body.",
                "JSON உடலுடன் POST கோரிக்கை அனுப்பும். URL, உடலை மாற்றிக்கொள்ளுங்கள்.");
        e("linux", "download+file|download+url|wget|curl+download",
                "curl -O <url>",
                "Downloads a file and keeps its name. Wget with the URL does the same.",
                "file-ஐ அதே பெயரில் பதிவிறக்கும். wget-உம் இதையே செய்யும்.");
        e("linux", "count+lines|line+count|wc",
                "wc -l file",
                "Counts the lines in a file.",
                "file-இல் உள்ள வரிகளை எண்ணும்.");
        e("linux", "memory+usage|free+memory|ram+usage|check+memory|check+ram",
                "free -h",
                "Shows used and free memory in readable sizes.",
                "பயன்படுத்திய மற்றும் காலி நினைவகத்தைக் காட்டும்.");
        e("linux", "symlink|symbolic+link|soft+link|create+link",
                "ln -s <target> <link-name>",
                "Creates a symbolic link that points to the target.",
                "target-ஐ சுட்டிக்காட்டும் symbolic link உருவாக்கும்.");
        e("linux", "repeat+command|run+every|watch+command",
                "watch -n 5 <command>",
                "Runs a command again every five seconds and shows the output.",
                "ஒரு command-ஐ ஐந்து வினாடிக்கு ஒருமுறை மீண்டும் இயக்கிக் காட்டும்.");
        e("linux", "command+history|search+history|history",
                "history | grep <word>",
                "Searches the commands you typed earlier. Control R does it live in the shell.",
                "முன்பு தட்டச்சு செய்த command-களில் தேடும்.");
        e("linux", "count+unique|duplicate+lines|sort+unique|uniq",
                "sort file | uniq -c",
                "Sorts the lines and counts how many times each appears.",
                "வரிகளை வரிசைப்படுத்தி ஒவ்வொன்றும் எத்தனை முறை வருகிறது என்று எண்ணும்.");
        e("linux", "set+environment+variable|env+variable|export+variable|export",
                "export NAME=value",
                "Sets an environment variable for the current shell and what it starts.",
                "இப்போதைய shell-க்கு ஒரு environment variable அமைக்கும்.");
        e("linux", "which+java|java+version|check+java|java+path",
                "java -version",
                "Shows which Java version is on your path. Use which java to see where it lives.",
                "உங்கள் path-இல் உள்ள Java பதிப்பைக் காட்டும்.");
        e("linux", "edit+cron|schedule+job|crontab+edit|crontab",
                "crontab -e",
                "Opens your cron jobs for editing. crontab dash l lists them.",
                "உங்கள் cron வேலைகளைத் திருத்தத் திறக்கும்.");

        // ------------------------------------------------------------------ adb
        e("adb", "list+devices|connected+devices|devices|check+device",
                "adb devices",
                "Lists the phones and emulators that are connected.",
                "இணைக்கப்பட்ட phone-கள், emulator-களைக் காட்டும்.");
        e("adb", "install+apk|install+app|sideload|install",
                "adb install -r app.apk",
                "Installs an apk, replacing the old version and keeping its data.",
                "apk-ஐ நிறுவும், பழைய பதிப்பை மாற்றும், தரவு அப்படியே இருக்கும்.");
        e("adb", "uninstall+app|remove+app|uninstall",
                "adb uninstall com.example.app",
                "Removes an app by its package name.",
                "package பெயர் மூலம் ஒரு app-ஐ நீக்கும்.");
        e("adb", "clear+logcat|clear+logs|wipe+log",
                "adb logcat -c",
                "Clears the log buffer, so the next logcat shows only new lines.",
                "log buffer-ஐ அழிக்கும், அடுத்த logcat புதிய வரிகளை மட்டும் காட்டும்.");
        e("adb", "logcat+tag|filter+log|filter+logcat|logcat+filter",
                "adb logcat -s TAG",
                "Shows only the log lines with that tag.",
                "அந்த tag உள்ள log வரிகளை மட்டும் காட்டும்.");
        e("adb", "logcat|show+logs|view+log|device+log|get+logs",
                "adb logcat",
                "Streams the device log.",
                "device log-ஐ நேரடியாகக் காட்டும்.");
        e("adb", "shell|open+shell|device+shell|command+line",
                "adb shell",
                "Opens a shell on the device.",
                "device-இல் shell-ஐத் திறக்கும்.");
        e("adb", "push+file|copy+to+phone|send+file+to+phone|upload+file+to+phone|copy+file+to+phone",
                "adb push local.txt /sdcard/",
                "Copies a file from your computer to the phone.",
                "உங்கள் கணினியிலிருந்து phone-க்கு file-ஐ நகலெடுக்கும்.");
        e("adb", "pull+file|copy+from+phone|copy+file+from+phone|get+file+from+phone|download+file+from+phone",
                "adb pull /sdcard/file.txt .",
                "Copies a file from the phone to the current folder.",
                "phone-இலிருந்து இப்போதைய folder-க்கு file-ஐ நகலெடுக்கும்.");
        e("adb", "screenshot|take+screenshot|capture+screen",
                "adb exec-out screencap -p > screen.png",
                "Takes a screenshot and saves it on your computer.",
                "screenshot எடுத்து உங்கள் கணினியில் சேமிக்கும்.");
        e("adb", "record+screen|screen+record|screenrecord",
                "adb shell screenrecord /sdcard/demo.mp4",
                "Records the screen for up to three minutes. Pull the file after.",
                "மூன்று நிமிடம் வரை திரையைப் பதிவு செய்யும். பிறகு file-ஐ pull செய்யுங்கள்.");
        e("adb", "clear+app+data|clear+data|reset+app|wipe+app+data",
                "adb shell pm clear com.example.app",
                "Clears the data and cache of an app, as if freshly installed.",
                "ஒரு app-இன் தரவு, cache-ஐ அழிக்கும்; புதிதாக நிறுவியது போல ஆகும்.");
        e("adb", "start+activity|launch+app|open+app|start+app",
                "adb shell am start -n com.example.app/.MainActivity",
                "Starts an activity by its package and class.",
                "package மற்றும் class மூலம் ஒரு activity-ஐத் தொடங்கும்.");
        e("adb", "force+stop|kill+app|stop+app",
                "adb shell am force-stop com.example.app",
                "Force stops an app.",
                "ஒரு app-ஐ வலுக்கட்டாயமாக நிறுத்தும்.");
        e("adb", "reboot|restart+phone|restart+device",
                "adb reboot",
                "Restarts the device.",
                "device-ஐ மறுதொடக்கம் செய்யும்.");
        e("adb", "wireless|connect+wifi|connect+over+wifi|adb+ip|tcpip",
                "adb connect 192.168.1.5:5555",
                "Connects over wifi. On Android 11 and later pair first with adb pair, using the pairing code from developer options.",
                "wifi மூலம் இணைக்கும். Android 11-க்கு பிறகு முதலில் adb pair செய்யுங்கள்.");
        e("adb", "list+packages|find+package|package+name|installed+apps",
                "adb shell pm list packages | grep name",
                "Lists installed package names that contain the word.",
                "அந்த சொல் உள்ள நிறுவப்பட்ட package பெயர்களைக் காட்டும்.");
        e("adb", "port+forward|reverse+port|reverse|forward+port",
                "adb reverse tcp:8080 tcp:8080",
                "Lets the phone reach port 8080 of your computer.",
                "உங்கள் கணினியின் 8080 போர்ட்டை phone அணுக உதவும்.");
        e("adb", "restart+server|kill+server|adb+not+working|adb+offline",
                "adb kill-server",
                "Stops the adb server. Run adb start-server after, which fixes most offline problems.",
                "adb server-ஐ நிறுத்தும். பிறகு adb start-server இயக்குங்கள்.");

        // ------------------------------------------------------------------ docker
        e("docker", "running+containers|list+containers|show+containers|containers+running|docker+ps",
                "docker ps",
                "Lists running containers. Add dash a to see stopped ones too.",
                "ஓடும் container-களைக் காட்டும். நின்றவற்றையும் காண -a சேர்க்கவும்.");
        e("docker", "all+containers|stopped+containers",
                "docker ps -a",
                "Lists all containers, running or stopped.",
                "ஓடும், நின்ற அனைத்து container-களையும் காட்டும்.");
        e("docker", "list+images|show+images|images",
                "docker images",
                "Lists the images on your machine.",
                "உங்கள் கணினியில் உள்ள image-களைக் காட்டும்.");
        e("docker", "run+container|start+container+from+image|run+image|docker+run",
                "docker run -d -p 8080:80 --name web nginx",
                "Runs a container in the background, mapping port 8080 on your machine to 80 inside.",
                "container-ஐ பின்னணியில் இயக்கும்; உங்கள் 8080 போர்ட்டை உள்ளே 80-உடன் இணைக்கும்.");
        e("docker", "stop+container|stop",
                "docker stop <container>",
                "Stops a running container gently.",
                "ஓடும் container-ஐ மென்மையாக நிறுத்தும்.");
        e("docker", "remove+container|delete+container",
                "docker rm <container>",
                "Removes a stopped container.",
                "நின்ற container-ஐ நீக்கும்.");
        e("docker", "remove+image|delete+image",
                "docker rmi <image>",
                "Removes an image.",
                "ஒரு image-ஐ நீக்கும்.");
        e("docker", "container+logs|show+logs|follow+logs|docker+logs|logs",
                "docker logs -f <container>",
                "Follows the logs of a container.",
                "container-இன் log-களை நேரடியாகக் காட்டும்.");
        e("docker", "shell+into+container|shell+inside+container|enter+container|exec|bash+into|go+inside+container|login+container|get+shell+container|open+shell+container",
                "docker exec -it <container> sh",
                "Opens a shell inside a running container. Use bash if the image has it.",
                "ஓடும் container-க்குள் shell-ஐத் திறக்கும்.");
        e("docker", "build+image|build",
                "docker build -t myapp:1.0 .",
                "Builds an image from the Dockerfile in the current folder and names it.",
                "இப்போதைய folder-இல் உள்ள Dockerfile-இலிருந்து image உருவாக்கி பெயரிடும்.");
        e("docker", "compose+up|start+compose|compose+start|docker+compose",
                "docker compose up -d",
                "Starts all services of the compose file in the background.",
                "compose file-இல் உள்ள அனைத்து service-களையும் பின்னணியில் தொடங்கும்.");
        e("docker", "compose+down|stop+compose|compose+stop|down+compose|compose+down+command",
                "docker compose down",
                "Stops and removes the compose containers and network.",
                "compose container-களையும் network-ஐயும் நிறுத்தி நீக்கும்.");
        e("docker", "clean+up|prune|free+space|remove+unused|cleanup",
                "docker system prune",
                "Removes stopped containers, unused networks and dangling images. It asks before it does.",
                "நின்ற container-கள், பயன்படாத network-கள், dangling image-களை நீக்கும். முன் கேட்கும்.");
        e("docker", "copy+file+container|docker+cp|copy+from+container|copy+to+container",
                "docker cp <container>:/path/file .",
                "Copies a file out of a container to the current folder.",
                "container-இலிருந்து file-ஐ இப்போதைய folder-க்கு நகலெடுக்கும்.");
        e("docker", "resource+usage|container+stats|stats|cpu+usage",
                "docker stats",
                "Shows live CPU and memory use of containers.",
                "container-களின் CPU, நினைவகப் பயன்பாட்டை நேரடியாகக் காட்டும்.");
        e("docker", "inspect|container+ip|container+details",
                "docker inspect <container>",
                "Shows everything about a container as JSON, including its IP.",
                "container பற்றிய அனைத்தையும் JSON-ஆகக் காட்டும்.");
        e("docker", "pull+image|download+image|pull",
                "docker pull <image>",
                "Downloads an image from the registry.",
                "registry-இலிருந்து image-ஐ பதிவிறக்கும்.");
        e("docker", "list+volumes|volumes|show+volumes",
                "docker volume ls",
                "Lists the volumes.",
                "volume-களைக் காட்டும்.");

        // ------------------------------------------------------------------ kubectl
        e("kubectl", "list+pods|get+pods|show+pods|pods",
                "kubectl get pods",
                "Lists the pods in the current namespace. Add dash A for all namespaces.",
                "இப்போதைய namespace-இல் உள்ள pod-களைக் காட்டும்.");
        e("kubectl", "pod+logs|logs",
                "kubectl logs -f <pod>",
                "Follows the logs of a pod.",
                "ஒரு pod-இன் log-களை நேரடியாகக் காட்டும்.");
        e("kubectl", "describe+pod|describe|why+pod+failing|pod+events",
                "kubectl describe pod <pod>",
                "Shows details and recent events of a pod, which is where you see why it fails.",
                "ஒரு pod-இன் விவரங்கள், நிகழ்வுகளைக் காட்டும்; ஏன் தோல்வி என்று இங்கே தெரியும்.");
        e("kubectl", "apply+file|apply+yaml|deploy+yaml|apply",
                "kubectl apply -f file.yaml",
                "Creates or updates resources from a YAML file.",
                "YAML file-இலிருந்து resource-களை உருவாக்கும் அல்லது புதுப்பிக்கும்.");
        e("kubectl", "shell+into+pod|exec+pod|enter+pod|exec",
                "kubectl exec -it <pod> -- sh",
                "Opens a shell inside a pod.",
                "ஒரு pod-க்குள் shell-ஐத் திறக்கும்.");
        e("kubectl", "restart+deployment|rollout+restart|restart+pods|restart",
                "kubectl rollout restart deployment <name>",
                "Restarts the pods of a deployment one by one.",
                "ஒரு deployment-இன் pod-களை ஒவ்வொன்றாக மறுதொடக்கம் செய்யும்.");
        e("kubectl", "port+forward|forward+port",
                "kubectl port-forward <pod> 8080:80",
                "Forwards port 8080 on your machine to port 80 of the pod.",
                "உங்கள் 8080 போர்ட்டை pod-இன் 80-க்கு அனுப்பும்.");
        e("kubectl", "list+services|get+services|services",
                "kubectl get svc",
                "Lists the services.",
                "service-களைக் காட்டும்.");
        e("kubectl", "contexts|switch+cluster|current+context|which+cluster",
                "kubectl config get-contexts",
                "Lists your clusters. Switch with kubectl config use-context and the name.",
                "உங்கள் cluster-களைக் காட்டும்.");

        // ------------------------------------------------------------------ sql
        e("sql", "select+all|basic+select|select+query|select+syntax|select",
                "SELECT * FROM table_name WHERE condition;",
                "Reads rows from a table that match the condition.",
                "நிபந்தனைக்குப் பொருந்தும் வரிசைகளை table-இலிருந்து படிக்கும்.");
        e("sql", "inner+join|join+two+tables|join",
                "SELECT a.*, b.* FROM a INNER JOIN b ON a.id = b.a_id;",
                "Returns only the rows that have a match in both tables.",
                "இரண்டு table-களிலும் பொருத்தம் உள்ள வரிசைகளை மட்டும் தரும்.");
        e("sql", "left+join|left+outer+join",
                "SELECT a.*, b.* FROM a LEFT JOIN b ON a.id = b.a_id;",
                "Returns every row of the left table, with empty values where the right has no match.",
                "இடது table-இன் எல்லா வரிசைகளையும் தரும்; வலதில் பொருத்தம் இல்லாவிட்டால் காலி மதிப்பு.");
        e("sql", "group+by|count+per|having|duplicates|find+duplicates",
                "SELECT col, COUNT(*) FROM t GROUP BY col HAVING COUNT(*) > 1;",
                "Counts rows per value and keeps the values that appear more than once. That finds duplicates.",
                "ஒவ்வொரு மதிப்புக்கும் வரிசைகளை எண்ணி, ஒன்றுக்கு மேல் வருபவற்றை வைக்கும். இது duplicate-களைக் கண்டுபிடிக்கும்.");
        e("sql", "limit|top+ten|first+ten|order+by|sort+rows|top+rows",
                "SELECT * FROM t ORDER BY col DESC LIMIT 10;",
                "Top ten rows by a column. In Oracle use FETCH FIRST 10 ROWS ONLY, in SQL Server use TOP 10.",
                "ஒரு column-இன்படி முதல் பத்து வரிசைகள். Oracle-இல் FETCH FIRST 10 ROWS ONLY, SQL Server-இல் TOP 10.");
        e("sql", "insert+row|insert+into|add+row|insert",
                "INSERT INTO t (a, b) VALUES (1, 'x');",
                "Adds a row.",
                "ஒரு வரிசையைச் சேர்க்கும்.");
        e("sql", "update+row|update+table|update+syntax|update",
                "UPDATE t SET a = 1 WHERE id = 5;",
                "Changes rows. Always check the where part, or every row changes.",
                "வரிசைகளை மாற்றும். where பகுதியை எப்போதும் சரிபாருங்கள், இல்லையெனில் எல்லா வரிசையும் மாறும்.");
        e("sql", "delete+row|delete+from|delete+syntax|delete",
                "DELETE FROM t WHERE id = 5;",
                "Deletes rows. Without a where part it deletes all of them.",
                "வரிசைகளை நீக்கும். where இல்லாவிட்டால் எல்லாவற்றையும் நீக்கும்.");
        e("sql", "create+table|new+table|make+table",
                "CREATE TABLE t (id INT PRIMARY KEY, name VARCHAR(100));",
                "Creates a table with an id and a name.",
                "id, name உடன் ஒரு table உருவாக்கும்.");
        e("sql", "add+column|new+column|alter+table",
                "ALTER TABLE t ADD COLUMN c INT;",
                "Adds a column. In Oracle and SQL Server leave out the word COLUMN.",
                "ஒரு column சேர்க்கும். Oracle, SQL Server-இல் COLUMN என்ற சொல்லை விடுங்கள்.");
        e("sql", "create+index|add+index|index",
                "CREATE INDEX idx_name ON t (col);",
                "Makes lookups on that column faster.",
                "அந்த column-இல் தேடலை வேகமாக்கும்.");
        e("sql", "count+distinct|unique+count|distinct+count",
                "SELECT COUNT(DISTINCT col) FROM t;",
                "Counts the different values in a column.",
                "ஒரு column-இல் உள்ள வெவ்வேறு மதிப்புகளை எண்ணும்.");
        e("sql", "second+highest|second+largest|nth+highest|second+max|second+highest+salary",
                "SELECT MAX(salary) FROM emp WHERE salary < (SELECT MAX(salary) FROM emp);",
                "Finds the second highest salary: the highest of everything below the highest.",
                "இரண்டாவது அதிக சம்பளம்: அதிகத்துக்குக் கீழே உள்ளவற்றில் அதிகமானது.");
        e("sql", "union+all|union",
                "SELECT a FROM t1 UNION ALL SELECT a FROM t2;",
                "Stacks the results. UNION removes duplicates, UNION ALL keeps them and is faster.",
                "முடிவுகளை அடுக்கும். UNION duplicate-களை நீக்கும், UNION ALL வைத்திருக்கும், வேகமானது.");
        e("sql", "like|pattern+match|starts+with|wildcard",
                "SELECT * FROM t WHERE name LIKE 'A%';",
                "Percent matches any number of characters, underscore matches one.",
                "percent எத்தனை எழுத்தையும், underscore ஒரு எழுத்தையும் குறிக்கும்.");
        e("sql", "between|date+range|range+query",
                "SELECT * FROM t WHERE d BETWEEN '2026-01-01' AND '2026-01-31';",
                "Both ends are included.",
                "இரண்டு எல்லைகளும் அடங்கும்.");
        e("sql", "case+when|conditional|if+else",
                "SELECT CASE WHEN a > 1 THEN 'big' ELSE 'small' END FROM t;",
                "An if else inside a query.",
                "query-க்குள் if else போல.");
        e("sql", "coalesce|null+default|replace+null|handle+null|null+value",
                "SELECT COALESCE(a, 0) FROM t;",
                "Gives the first value that is not null, here zero when a is null.",
                "null அல்லாத முதல் மதிப்பைத் தரும்; இங்கே a null என்றால் பூஜ்யம்.");
        e("sql", "transaction|rollback|commit+transaction|begin+transaction",
                "BEGIN; UPDATE t SET a = 1 WHERE id = 5; COMMIT;",
                "Groups statements so they all happen or none do. Say ROLLBACK instead of COMMIT to cancel. SQL Server wants BEGIN TRANSACTION, and in Oracle a transaction starts by itself.",
                "statement-களை ஒன்றாக்கும்; எல்லாம் நடக்கும் அல்லது எதுவும் நடக்காது. ரத்து செய்ய COMMIT-க்கு பதில் ROLLBACK.");
        e("sql", "foreign+key|add+foreign+key|reference+table",
                "ALTER TABLE child ADD CONSTRAINT fk_child FOREIGN KEY (parent_id) REFERENCES parent (id);",
                "Links a column to another table's key.",
                "ஒரு column-ஐ மற்றொரு table-இன் key-உடன் இணைக்கும்.");
        e("sql", "explain|query+plan|slow+query|execution+plan",
                "EXPLAIN SELECT * FROM t WHERE id = 5;",
                "Shows how the database will run the query. In Oracle use EXPLAIN PLAN FOR.",
                "database அந்த query-ஐ எப்படி இயக்கும் என்று காட்டும்.");
        e("sql", "truncate|empty+table|clear+table",
                "TRUNCATE TABLE t;",
                "Deletes all rows quickly. In MySQL and Oracle it cannot be rolled back.",
                "எல்லா வரிசைகளையும் விரைவாக நீக்கும். MySQL, Oracle-இல் திரும்பப் பெற முடியாது.");

        // ------------------------------------------------------------------ regex
        e("regex", "digits|numbers|match+number|only+numbers|one+or+more+digits",
                "\\d+",
                "One or more digits. In a Java string write it with two backslashes.",
                "ஒன்று அல்லது அதற்கு மேற்பட்ட இலக்கங்கள். Java string-இல் இரண்டு backslash எழுதுங்கள்.");
        e("regex", "email|mail+address|match+email",
                "[\\w.+-]+@[\\w-]+\\.[\\w.-]+",
                "A simple email pattern. Good enough for checks, not a full validator.",
                "எளிய மின்னஞ்சல் pattern. சோதனைக்குப் போதும்; முழு validator அல்ல.");
        e("regex", "indian+phone|mobile+number|phone+number|phone",
                "[6-9]\\d{9}",
                "A ten digit Indian mobile number starting with 6, 7, 8 or 9.",
                "6, 7, 8 அல்லது 9-இல் தொடங்கும் பத்து இலக்க இந்திய மொபைல் எண்.");
        e("regex", "pincode|pin+code|postal+code|zip+code",
                "\\d{6}",
                "A six digit Indian pin code.",
                "ஆறு இலக்க இந்திய pin code.");
        e("regex", "ip+address|ipv4|match+ip",
                "(\\d{1,3}\\.){3}\\d{1,3}",
                "A rough IPv4 address pattern. It does not check that each part is at most 255.",
                "தோராயமான IPv4 முகவரி pattern. ஒவ்வொரு பகுதியும் 255-க்குள் என்று சரிபார்க்காது.");
        e("regex", "date+format|yyyy+mm+dd|iso+date|match+date|date",
                "\\d{4}-\\d{2}-\\d{2}",
                "A date like 2026-11-14.",
                "2026-11-14 போன்ற தேதி.");
        e("regex", "whitespace|spaces|blank|match+space",
                "\\s+",
                "One or more spaces, tabs or line breaks.",
                "ஒன்று அல்லது அதற்கு மேற்பட்ட இடைவெளி, tab அல்லது புதிய வரி.");
        e("regex", "word+characters|letters+digits+underscore|word+character",
                "\\w+",
                "One or more letters, digits or underscores.",
                "ஒன்று அல்லது அதற்கு மேற்பட்ட எழுத்து, இலக்கம் அல்லது underscore.");
        e("regex", "non+greedy|lazy|shortest+match|greedy",
                ".*?",
                "The question mark after star makes it lazy: it takes as little as possible.",
                "star-க்குப் பின் வரும் கேள்விக்குறி குறைந்த அளவே எடுக்கச் செய்யும்.");
        e("regex", "word+boundary|whole+word",
                "\\bword\\b",
                "Matches word only as a whole word.",
                "word-ஐ முழு சொல்லாக மட்டும் பொருத்தும்.");
        e("regex", "start+of+line|end+of+line|anchors|start+and+end|beginning+of+string",
                "^text$",
                "Caret is the start and dollar is the end, so the whole string must be exactly text.",
                "caret தொடக்கம், dollar முடிவு; முழு string-உம் அதுவாகவே இருக்க வேண்டும்.");
        e("regex", "lookahead|followed+by",
                "foo(?=bar)",
                "Matches foo only when bar follows it, without taking bar.",
                "bar தொடர்ந்தால் மட்டும் foo-ஐ பொருத்தும்; bar-ஐ எடுக்காது.");
        e("regex", "non+capturing+group|group+without+capture|non+capturing",
                "(?:abc)+",
                "A group that does not capture, used to repeat abc.",
                "capture செய்யாத group; abc-ஐ திரும்பத் திரும்ப பொருத்த.");
        e("regex", "hex+colour|hex+color|colour+code|color+code",
                "#[0-9a-fA-F]{6}",
                "A six digit hex colour like #1a2b3c.",
                "#1a2b3c போன்ற ஆறு இலக்க hex நிறம்.");
        e("regex", "one+of+these|character+class|any+of|range+of+letters|lowercase+letters|letters+only",
                "[a-z]+",
                "One or more lower case letters. Put a caret first, like [^a-z], to mean anything but.",
                "ஒன்று அல்லது அதற்கு மேற்பட்ட சிறிய எழுத்துகள். [^a-z] என்றால் அவை தவிர மற்றவை.");

        // ------------------------------------------------------------------ java
        e("java", "read+file|read+lines|read+text+file|file+to+list",
                "List<String> lines = Files.readAllLines(Path.of(\"a.txt\"));",
                "Reads a whole text file into a list of lines.",
                "முழு text file-ஐ வரிகளின் பட்டியலாகப் படிக்கும்.");
        e("java", "write+file|write+text|save+text|write+string",
                "Files.writeString(Path.of(\"a.txt\"), text);",
                "Writes a string to a file. Java 11 and later.",
                "ஒரு string-ஐ file-இல் எழுதும். Java 11 மற்றும் அதற்குப் பிறகு.");
        e("java", "stream+filter|filter+map|stream+collect|filter+list|stream",
                "list.stream().filter(x -> x > 1).map(x -> x * 2).collect(Collectors.toList());",
                "Keeps the items above one, doubles them and collects them into a list.",
                "ஒன்றுக்கு மேற்பட்டவற்றை வைத்து, இரட்டிப்பாக்கி, பட்டியலாகச் சேகரிக்கும்.");
        e("java", "group+by|grouping|group+list",
                "list.stream().collect(Collectors.groupingBy(Person::getCity));",
                "Groups a list into a map from city to the people in it.",
                "பட்டியலை நகரம் → அங்குள்ளவர்கள் என்ற map-ஆகக் குழுவாக்கும்.");
        e("java", "sort+list|sort+by|sort+objects|comparator|sort",
                "list.sort(Comparator.comparing(Person::getName));",
                "Sorts a list of objects by one field.",
                "பொருள்களின் பட்டியலை ஒரு field-இன்படி வரிசைப்படுத்தும்.");
        e("java", "join+strings|join+list|comma+separated|list+to+string",
                "String.join(\", \", list);",
                "Joins a list of strings with commas.",
                "string பட்டியலை காற்புள்ளிகளுடன் இணைக்கும்.");
        e("java", "optional|null+default|avoid+null",
                "Optional.ofNullable(x).orElse(defaultValue);",
                "Gives x, or the default when x is null.",
                "x-ஐத் தரும்; null என்றால் இயல்புநிலையைத் தரும்.");
        e("java", "try+with+resources|close+resource|auto+close",
                "try (BufferedReader r = Files.newBufferedReader(path)) { ... }",
                "Closes the reader for you at the end of the block, even on an exception.",
                "block முடிவில் reader-ஐ தானாக மூடும், exception வந்தாலும்.");
        e("java", "current+date|today+date|local+date|date+now",
                "LocalDate.now()",
                "Today's date. LocalDateTime.now() adds the time.",
                "இன்றைய தேதி. LocalDateTime.now() நேரத்தையும் சேர்க்கும்.");
        e("java", "format+date|date+format+pattern|date+to+string",
                "date.format(DateTimeFormatter.ofPattern(\"dd-MM-yyyy\"));",
                "Formats a date as day, month, year.",
                "தேதியை நாள்-மாதம்-ஆண்டு என வடிவமைக்கும்.");
        e("java", "thread+pool|executor|background+thread|run+in+background",
                "ExecutorService ex = Executors.newFixedThreadPool(4);",
                "A pool of four threads. Submit tasks with ex.submit and call ex.shutdown at the end.",
                "நான்கு thread-கள் கொண்ட pool. ex.submit மூலம் வேலைகளை அனுப்பவும்.");
        e("java", "string+to+int|parse+int|convert+string+to+number|string+to+integer",
                "int n = Integer.parseInt(s);",
                "Turns a string into an int. It throws NumberFormatException when the text is not a number.",
                "string-ஐ int-ஆக மாற்றும். எண் அல்லாவிட்டால் NumberFormatException வரும்.");
        e("java", "immutable+list|list+of|create+list|new+list",
                "List<Integer> nums = List.of(1, 2, 3);",
                "A fixed list that cannot be changed. Java 9 and later.",
                "மாற்ற முடியாத பட்டியல். Java 9 மற்றும் அதற்குப் பிறகு.");
        e("java", "iterate+map|loop+map|map+entries|for+each+map",
                "for (Map.Entry<String, Integer> e : map.entrySet()) { ... }",
                "Loops over the keys and values of a map.",
                "map-இன் key, value-களில் சுற்றி வரும்.");
        e("java", "equals+hashcode|compare+objects|null+safe+equals",
                "Objects.equals(a, b)",
                "Compares two objects and is safe when either is null. Objects.hash(a, b) builds a hash code.",
                "இரண்டு பொருள்களை ஒப்பிடும்; ஏதாவது null ஆனாலும் பாதுகாப்பு.");
        e("java", "string+builder|build+string|append+strings",
                "new StringBuilder().append(a).append(b).toString();",
                "Builds a string piece by piece without making many temporary strings.",
                "பல தற்காலிக string-கள் உருவாக்காமல் ஒவ்வொன்றாக string கட்டும்.");
        e("java", "maven+build|maven+install|mvn+clean+install|build+with+maven|maven+clean",
                "mvn clean install",
                "Cleans, builds, tests and installs the project into your local repository. Add dash DskipTests to skip tests.",
                "project-ஐ clean செய்து, build, test செய்து உங்கள் local repository-இல் நிறுவும். tests தவிர்க்க -DskipTests.");
        e("java", "maven+test|run+tests|mvn+test",
                "mvn test",
                "Runs the unit tests.",
                "unit test-களை இயக்கும்.");
        e("java", "gradle+build|build+with+gradle|gradlew",
                "./gradlew build",
                "Builds the project and runs its tests with the Gradle wrapper.",
                "Gradle wrapper மூலம் project-ஐ build செய்து test இயக்கும்.");
        e("java", "run+jar|java+jar|start+jar|execute+jar",
                "java -jar app.jar",
                "Runs a jar. Add dash Xmx512m before dash jar to cap the heap at 512 megabytes.",
                "jar-ஐ இயக்கும். heap-ஐ 512 MB-க்குள் வைக்க -jar-க்கு முன் -Xmx512m சேர்க்கவும்.");
        e("java", "thread+dump|jstack|hung+java|java+stuck|java+process+list|jps",
                "jstack <pid>",
                "Prints every thread's stack of a running Java process. Find the id with jps dash l.",
                "ஓடும் Java process-இன் எல்லா thread stack-களையும் காட்டும். id-ஐ jps -l மூலம் காணலாம்.");

        // ------------------------------------------------------------------ ofbiz
        e("ofbiz", "find+one|find+by+primary+key|find+product|get+value|findone|read+record",
                "GenericValue product = delegator.findOne(\"Product\", UtilMisc.toMap(\"productId\", id), false);",
                "Reads one record by its primary key. The last argument is whether to use the cache.",
                "primary key மூலம் ஒரு record-ஐப் படிக்கும். கடைசி argument cache பயன்படுத்தலாமா என்பது.");
        e("ofbiz", "entity+query|entityquery|query+list|find+list|find+records|query+entity|entity+find",
                "EntityQuery.use(delegator).from(\"Product\").where(\"productTypeId\", \"FINISHED_GOOD\").queryList();",
                "Finds a list of records with the entity query builder. Use queryFirst, queryOne or queryCount for other shapes.",
                "entity query builder மூலம் records பட்டியலைக் கண்டுபிடிக்கும். queryFirst, queryOne, queryCount-உம் உண்டு.");
        e("ofbiz", "order+by|sort+records|orderby|order+entity",
                "EntityQuery.use(delegator).from(\"Product\").orderBy(\"productId\").queryList();",
                "Sorts the result by a field. Put a minus in front for descending.",
                "முடிவை ஒரு field-இன்படி வரிசைப்படுத்தும். இறங்கு வரிசைக்கு முன்னால் minus.");
        e("ofbiz", "filter+by+date|active+records|from+date+thru+date|filterbydate|effective+date",
                "EntityQuery.use(delegator).from(\"ProductCategoryMember\").where(\"productId\", id).filterByDate().queryList();",
                "Keeps only records that are active now, by their from date and thru date.",
                "from date, thru date படி இப்போது செயலில் உள்ள records-ஐ மட்டும் வைக்கும்.");
        e("ofbiz", "run+service|call+service|runsync|invoke+service|dispatcher",
                "Map<String, Object> result = dispatcher.runSync(\"serviceName\", context);",
                "Calls a service and waits. Check the result with ServiceUtil.isError.",
                "ஒரு service-ஐ அழைத்துக் காத்திருக்கும். முடிவை ServiceUtil.isError மூலம் சோதிக்கவும்.");
        e("ofbiz", "service+error|return+error|error+result|serviceutil+error|check+error",
                "if (ServiceUtil.isError(result)) { return ServiceUtil.returnError(ServiceUtil.getErrorMessage(result)); }",
                "Passes a service error back to the caller.",
                "service பிழையை அழைத்தவருக்குத் திருப்பி அனுப்பும்.");
        e("ofbiz", "return+success|success+result|service+success",
                "return ServiceUtil.returnSuccess();",
                "The standard successful result of a Java service.",
                "Java service-இன் வழக்கமான வெற்றி முடிவு.");
        e("ofbiz", "create+record|create+value|make+value|new+record|insert+record|delegator+create",
                "GenericValue v = delegator.makeValue(\"Product\", \"productId\", id); v.create();",
                "Makes a new record and writes it to the database.",
                "புதிய record உருவாக்கி database-இல் எழுதும்.");
        e("ofbiz", "store+record|update+record|store+value|save+record",
                "GenericValue v = delegator.findOne(\"Product\", UtilMisc.toMap(\"productId\", id), false); v.set(\"description\", \"New\"); v.store();",
                "Reads a record, changes a field and saves it.",
                "ஒரு record-ஐப் படித்து, field-ஐ மாற்றி, சேமிக்கும்.");
        e("ofbiz", "remove+record|delete+record|remove+value",
                "delegator.removeByAnd(\"ProductPrice\", UtilMisc.toMap(\"productId\", id));",
                "Deletes the records that match the fields.",
                "அந்த field-களுக்குப் பொருந்தும் records-ஐ நீக்கும்.");
        e("ofbiz", "next+sequence|sequence+id|new+id|next+seq+id|generate+id",
                "String id = delegator.getNextSeqId(\"Product\");",
                "Gets the next primary key id for an entity.",
                "ஒரு entity-க்கான அடுத்த primary key id-ஐப் பெறும்.");
        e("ofbiz", "log+info|logging|debug+log|log+error|write+log",
                "Debug.logInfo(\"message\", MODULE);",
                "Writes to the log. Debug.logError takes the exception first, then MODULE.",
                "log-இல் எழுதும். Debug.logError முதலில் exception-ஐ எடுக்கும்.");
        e("ofbiz", "is+empty|empty+check|check+empty|null+or+empty",
                "UtilValidate.isEmpty(value)",
                "True when a string, collection or map is null or empty.",
                "string, collection, map null அல்லது காலியாக இருந்தால் true.");
        e("ofbiz", "current+timestamp|now+timestamp|timestamp|date+time+now",
                "UtilDateTime.nowTimestamp()",
                "The current time as a Timestamp.",
                "இப்போதைய நேரம் Timestamp-ஆக.");
        e("ofbiz", "service+definition|define+service|services+xml|new+service|declare+service",
                "<service name=\"myService\" engine=\"java\" location=\"org.example.MyServices\" invoke=\"myService\">",
                "A service definition in the services dot xml file. Inside it add attribute lines with mode IN or OUT.",
                "services.xml-இல் service வரையறை. உள்ளே mode IN அல்லது OUT உடன் attribute வரிகளைச் சேர்க்கவும்.");
        e("ofbiz", "start+ofbiz|run+ofbiz|start+server|launch+ofbiz",
                "./gradlew ofbiz",
                "Starts OFBiz with the Gradle wrapper. Seventeen point twelve and later.",
                "Gradle wrapper மூலம் OFBiz-ஐத் தொடங்கும். 17.12 மற்றும் அதற்குப் பிறகு.");
        e("ofbiz", "load+data|load+demo+data|loadall|load+all|initial+data",
                "./gradlew loadAll",
                "Loads the seed and demo data into the database.",
                "seed, demo தரவை database-இல் ஏற்றும்.");
        e("ofbiz", "clean+all|cleanall|reset+ofbiz|clean+build",
                "./gradlew cleanAll",
                "Cleans the build and the data folders. You will need to load the data again.",
                "build, data folder-களை சுத்தம் செய்யும். தரவை மீண்டும் ஏற்ற வேண்டும்.");
        e("ofbiz", "default+login|default+password|admin+login|admin+password|webtools|login+ofbiz",
                "https://localhost:8443/webtools",
                "The OFBiz webtools page. The demo login is admin with the password ofbiz.",
                "OFBiz webtools பக்கம். demo உள்நுழைவு admin, கடவுச்சொல் ofbiz.");
    }
}
