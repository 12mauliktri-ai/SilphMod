package dev.silphmod.nativecheck;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Manual account switching, driven by pogoswitch's shell script. */
final class PogoAccounts {
    static final class Account {
        final String name;
        final long saved;
        final String note;
        final String version;

        Account(String name, long saved, String note, String version) {
            this.name = name;
            this.saved = saved;
            this.note = note == null ? "" : note;
            this.version = version == null ? "" : version;
        }

        String label() {
            String when = saved > 0
                    ? new SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(new Date(saved * 1000L))
                    : "never saved";
            return name + "  \u00b7  " + when + (version.isEmpty() ? "" : "  \u00b7  " + version);
        }
    }

    private PogoAccounts() {
    }

    static String run(String command) {
        StringBuilder text = new StringBuilder();
        try {
            Process process = new ProcessBuilder("su", "-c", command)
                    .redirectErrorStream(true).start();
            BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()));
            String line;
            while ((line = reader.readLine()) != null) text.append(line).append('\n');
            process.waitFor();
        } catch (Exception error) {
            text.append("error: ").append(error.toString());
        }
        return text.toString().trim();
    }

    private static String firstLine(String command) {
        String out = run(command).trim();
        int cut = out.indexOf('\n');
        return cut < 0 ? out : out.substring(0, cut).trim();
    }

    static String script() {
        String[] known = {"/data/local/pogo.sh", "/data/local/bin/pogo.sh",
                "/data/adb/service.d/pogo.sh", "/sdcard/pogo.sh"};
        for (String path : known) {
            if (!firstLine("test -f " + path + " && echo yes").isEmpty()) return path;
        }
        String found = firstLine("ls -d /data/local/*pogo*.sh 2>/dev/null | head -1");
        return found.isEmpty() ? known[0] : found;
    }

    static boolean available() {
        return !firstLine("test -f " + script() + " && echo yes").isEmpty();
    }

    static String store() {
        String found = firstLine("ls -d /data/local/pogo_accounts* 2>/dev/null | head -1");
        return found.isEmpty() ? "/data/local/pogo_accounts" : found;
    }

    private static String meta() {
        String store = store(), base = "/data/local/pogo_accounts";
        return store.startsWith(base) ? "/data/local/pogo_meta" + store.substring(base.length())
                : "/data/local/pogo_meta";
    }

    static String summary() {
        return "script: " + script() + "\naccounts: " + store();
    }

    static String call(String... args) {
        StringBuilder command = new StringBuilder("sh ").append(script());
        for (String arg : args) command.append(' ').append(quote(arg));
        return run(command.toString());
    }

    private static String quote(String value) {
        return "'" + value.replace("'", "'\\''") + "'";
    }

    static List<Account> list() {
        List<Account> accounts = new ArrayList<>();
        String names = run("ls -1 " + store() + " 2>/dev/null");
        for (String raw : names.split("\n")) {
            String name = raw.trim();
            if (name.isEmpty()) continue;
            long saved = number(run("cat " + meta() + "/" + name + ".time 2>/dev/null"));
            String note = run("cat " + meta() + "/" + name + ".note 2>/dev/null");
            String version = run("cat " + meta() + "/" + name + ".ver 2>/dev/null");
            accounts.add(new Account(name, saved, note, version));
        }
        return accounts;
    }

    private static long number(String text) {
        try {
            return Long.parseLong(text.trim());
        } catch (Exception ignored) {
            return 0;
        }
    }
}
