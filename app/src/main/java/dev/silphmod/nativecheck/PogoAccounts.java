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
        private static final int[] COLORS = {0xffe91e63, 0xff3f51b5, 0xff009688, 0xffff9800,
                0xff8e24aa, 0xff2196f3, 0xff4caf50, 0xfff44336};
        final String name;
        final long saved;
        final String note;
        final String version;
        final boolean current;

        Account(String name, long saved, String note, String version, boolean current) {
            this.name = name;
            this.saved = saved;
            this.note = note == null ? "" : note;
            this.version = version == null ? "" : version;
            this.current = current;
        }

        int color() {
            return COLORS[Math.abs(name.hashCode()) % COLORS.length];
        }

        String initial() {
            return name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase(Locale.US);
        }

        String when() {
            if (saved <= 0) return "never saved";
            long days = (System.currentTimeMillis() / 1000L - saved) / 86400L;
            if (days <= 0) return "used today";
            if (days == 1) return "used 1 d ago";
            return "used " + days + " d ago";
        }

        String label() {
            String when = saved > 0
                    ? new SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(new Date(saved * 1000L))
                    : "never saved";
            return name + "  \u00b7  " + when + (version.isEmpty() ? "" : "  \u00b7  " + version);
        }
    }

    static final class Snapshot {
        final String script, store, open;
        final List<Account> accounts;

        Snapshot(String script, String store, String open, List<Account> accounts) {
            this.script = script == null ? "" : script;
            this.store = store == null ? "" : store;
            this.open = open == null ? "" : open;
            this.accounts = accounts;
        }

        boolean ready() {
            return !script.isEmpty();
        }

        String summary() {
            return "script: " + (script.isEmpty() ? "not found" : script)
                    + "\naccounts: " + (store.isEmpty() ? "not found" : store);
        }
    }

    private PogoAccounts() {
    }

    private static final String PROBE =
            "S=''; for c in /data/local/pogo.sh /data/local/bin/pogo.sh " +
            "/data/adb/service.d/pogo.sh /sdcard/pogo.sh; do [ -f \"$c\" ] && S=\"$c\" && break; done; " +
            "[ -z \"$S\" ] && S=$(ls -d /data/local/*pogo*.sh 2>/dev/null | head -1); " +
            "D=$(ls -d /data/local/pogo_accounts* 2>/dev/null | head -1); " +
            "M=/data/local/pogo_meta; " +
            "case \"$D\" in /data/local/pogo_accounts*) M=\"/data/local/pogo_meta${D#/data/local/pogo_accounts}\";; esac; " +
            "echo \"SCRIPT=$S\"; echo \"STORE=$D\"; " +
            "echo \"CUR=$(cat /data/local/pogo_current${D#/data/local/pogo_accounts} 2>/dev/null)\"; " +
            "for n in $(ls -1 \"$D\" 2>/dev/null); do echo \"ACC=$n\"; " +
            "echo \"T=$(cat \"$M/$n.time\" 2>/dev/null)\"; " +
            "echo \"V=$(cat \"$M/$n.ver\" 2>/dev/null)\"; " +
            "echo \"N=$(cat \"$M/$n.note\" 2>/dev/null)\"; done";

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

    static Snapshot snapshot() {
        String script = "";
        String store = "";
        String open = "";
        List<Account> accounts = new ArrayList<>();
        String current = null;
        long time = 0;
        String version = "";
        String note = "";
        for (String raw : run(PROBE).split("\n")) {
            String line = raw.trim();
            if (line.startsWith("SCRIPT=")) {
                script = line.substring(7).trim();
            } else if (line.startsWith("STORE=")) {
                store = line.substring(6).trim();
            } else if (line.startsWith("CUR=")) {
                open = line.substring(4).trim();
            } else if (line.startsWith("ACC=")) {
                if (current != null)
                    accounts.add(new Account(current, time, note, version, current.equals(open)));
                current = line.substring(4).trim();
                time = 0;
                version = "";
                note = "";
            } else if (line.startsWith("T=")) {
                time = number(line.substring(2));
            } else if (line.startsWith("V=")) {
                version = line.substring(2).trim();
            } else if (line.startsWith("N=")) {
                note = line.substring(2).trim();
            }
        }
        if (current != null)
            accounts.add(new Account(current, time, note, version, current.equals(open)));
        return new Snapshot(script, store, open, accounts);
    }

    static String call(String script, String... args) {
        StringBuilder command = new StringBuilder("sh ");
        command.append(script.isEmpty() ? "/data/local/pogo.sh" : script);
        for (String arg : args) command.append(' ').append(quote(arg));
        return run(command.toString());
    }

    private static String quote(String value) {
        return "'" + value.replace("'", "'\\''") + "'";
    }

    private static long number(String text) {
        try {
            return Long.parseLong(text.trim());
        } catch (Exception ignored) {
            return 0;
        }
    }
}
