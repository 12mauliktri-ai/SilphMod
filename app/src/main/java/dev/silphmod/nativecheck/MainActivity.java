package dev.silphmod.nativecheck;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.*;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.*;

import dev.rootcatch.automation.ThrowQuality;
import dev.rootcatch.nativeengine.*;

import java.util.*;

public final class MainActivity extends Activity {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private NativeSettings settings;
    private String accountsScript = "";
    private String accountsOpen = "";
    private String accountsPkg = "";
    private String accountsQuery = "";
    private LinearLayout accountsGrid;
    private final List<PogoAccounts.Account> accountsAll = new ArrayList<>();
    private ModeUi ui;
    private int mode, pendingStart;
    private TextView status, details, elapsed, raidLocationClock, raidCooldown, raidRemaining, mightyHint;
    private CompoundButton mightyAll, mightyShiny, mightyHundo;
    private final TextView[] metrics = new TextView[6];
    private Button start, export, clear;
    private String inputError = "";
    private final ArrayList<View> edits = new ArrayList<>();
    private final Runnable refresh = new Runnable() {
        public void run() {
            render();
            handler.postDelayed(this, 750);
        }
    };

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        settings = new NativeSettings(this);
        pendingStart = state == null ? 0 : state.getInt("pendingStart", 0);
        ModeUi.theme(this);
        getWindow().setStatusBarColor(ModeUi.BG);
        getWindow().setNavigationBarColor(ModeUi.BG);
        getWindow().getDecorView().setSystemUiVisibility(
                android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR |
                        android.view.View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        mode = state == null ? getIntent().getIntExtra("mode", 0) : state.getInt("mode", 0);
        show();
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 10);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        mode = intent.getIntExtra("mode", mode);
        show();
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        state.putInt("mode", mode);
        state.putInt("pendingStart", pendingStart);
        super.onSaveInstanceState(state);
    }

    @Override
    protected void onResume() {
        super.onResume();
        handler.removeCallbacks(refresh);
        handler.post(refresh);
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(refresh);
        super.onPause();
    }

    private void eventBalls() {
        new SettingsDialogs(this).ballsDialog(settings.prefs.getString("event.balls", "7,3,2,1"), value -> {
            settings.prefs.edit().putString("event.balls", value).apply();
            show();
        });
    }

    private void section(LinearLayout parent, String label) {
        TextView title = ui.text(label, 15, ModeUi.ACCENT);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        title.setAccessibilityHeading(true);
        ui.space(parent, 12);
        parent.addView(title);
    }

    private void show() {
        edits.clear();
        mightyAll = mightyShiny = mightyHundo = null;
        mightyHint = null;
        inputError = "";
        ui = new ModeUi(this);
        status = null;
        start = null;
        raidLocationClock = null;
        raidCooldown = null;
        raidRemaining = null;
        if (mode != 6 && mode != 7 && mode != 8 && !NativeSessionWire.validMode(mode)) {
            ui.title("SilphMod", BuildConfig.VERSION_NAME);
            String[] titles = {"Accounts", "Enhancer", "Farmer", "Kecleon", "AutoRocket", "Settings"};
            String[] subtitles = {"Switch game account", "Manual play & assists", "Autocatch & autospin",
                    "Kecleon search (BETA)", "Grunt battles (BETA)", "Theme · engine · backup"};
            int[] colours = {0xff2196f3, 0xff8b5cf6, 0xff4caf50, 0xffff9800, 0xfff44336, 0xff607d8b};
            int[] targets = {8, 5, 1, 2, 3, 7};
            LinearLayout homeRow = null;
            int homeColumns = Math.max(1, Math.min(4, settings.prefs.getInt("homeCols", 2)));
            for (int i = 0; i < titles.length; i++) {
                if (i % homeColumns == 0) {
                    homeRow = ui.row();
                    ui.page.addView(homeRow);
                }
                final int target = targets[i];
                LinearLayout tile = homeTile(titles[i], subtitles[i], colours[i]);
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -2, 1f);
                int gap = ui.dp(5);
                params.setMargins(gap, gap, gap, gap);
                tile.setLayoutParams(params);
                tile.setOnClickListener(v -> open(target));
                homeRow.addView(tile);
            }
            if (!BuildConfig.RAID_API_BASE.isBlank()) {
                LinearLayout raid = ui.card("AUTORAID");
                raid.addView(ui.text("Raid battles & automatic catches", 23, ModeUi.TEXT));
                raid.addView(ui.text("28 cities · Free & premium passes · Team care", 14, ModeUi.MUTED));
                ui.button(raid, "Open AutoRaid", false).setOnClickListener(v -> open(6));
            }
            ui.show();
            return;
        }
        ui.button(ui.page, "‹  Modes", false).setOnClickListener(v -> {
            mode = 0;
            show();
        });
        ui.title(mode == 8 ? "Accounts" : mode == 7 ? "Settings" : mode == 6 ? "AutoRaid" : mode == 5 ? "Enhancer Mode" : mode == 1 ? "Farmer" : mode == 2 ? "Kecleon (BETA)" : "AutoRocket (BETA)", "SilphMod");
        status = ui.text(CheckService.view.status, 17, ModeUi.ACCENT);
        ui.page.addView(status);
        if (mode == 5) {
            elapsed = details = clear = null;
            enhancerSettings(new SettingsDialogs(this));
            serviceControls();
            ui.show();
            render();
            return;
        }
        if (mode == 6) {
            raidSettings();
            serviceControls();
            ui.show();
            render();
            return;
        }
        if (mode == 7) {
            settingsScreen();
            ui.show();
            return;
        }
        if (mode == 8) {
            accountsScreen();
            ui.show();
            return;
        }
        elapsed = ui.text("00:00:00", 16, ModeUi.MUTED);
        ui.page.addView(elapsed);
        details = ui.text("", 13, ModeUi.MUTED);
        ui.page.addView(details);
        String[] labels = mode == 5 ? new String[]{"Encounters", "Catches", "Rockets", "Shinies", "XP", "Stardust"} : mode == 1 ? new String[]{"Catches", "PokéStops", "Transferred", "Items deleted", "XP", "Stardust"} : new String[]{mode == 3 ? "Rockets" : "Encounters", "Catches", "Shinies", "Items deleted", "XP", "Stardust"};
        for (int row = 0; row < 3; row++) {
            LinearLayout line = ui.row();
            ui.page.addView(line);
            for (int col = 0; col < 2; col++)
                metrics[row * 2 + col] = ui.metric(line, labels[row * 2 + col]);
        }
        clear = ui.button(ui.page, "Clear statistics", false);
        clear.setOnClickListener(v -> {
            if (CheckService.view.running) return;
            inputError = "";
            settings.save(mode, new NativeSessionState.Totals());
            settings.prefs.edit().putLong("stats" + mode + ".elapsed", 0).apply();
            if (mode == 2) dev.rootcatch.ugphone.KecleonHost.clearHistory(this);
            if (mode == 3) NativeRocketHost.clear(this);
            render();
        });
        ui.space(ui.page, 16);
        SettingsDialogs dialogs = new SettingsDialogs(this);
        LinearLayout features = ui.card("Features");
        check(features, "Fix error 12", "fixLocation", false);
        if (mode == 1) {
            toggle(features, "Catches", "catches", true);
            section(features, "Mighty Pokémon");
            CompoundButton event = toggle(features, "Mighty Pokémon configuration", "automaticEventActions", true);
            LinearLayout eventOptions = ui.column();
            features.addView(eventOptions);
            eventOptions.setVisibility(event.isChecked() ? View.VISIBLE : View.GONE);
            event.setOnCheckedChangeListener((v, on) -> {
                settings.prefs.edit().putBoolean("automaticEventActions", on).apply();
                eventOptions.setVisibility(on ? View.VISIBLE : View.GONE);
            });
            setting(eventOptions, "Select mighty Pokémon", dev.rootcatch.automation.PokemonSelection.parse(settings.prefs.getString("event.species", EventSettings.DEFAULT_SPECIES)).size() + " selected").setOnClickListener(v -> new PokemonPickerDialog(this, settings.prefs.getString("event.species", EventSettings.DEFAULT_SPECIES), EventSettings.allowed()).show(value -> {
                settings.prefs.edit().putString("event.species", value).apply();
                show();
            }));
            mightyAll = check(eventOptions, "Catch all mighty Pokémon", "event.catchAll", false);
            mightyShiny = check(eventOptions, "Only catch shiny mighty", "event.shiny", true);
            mightyHundo = check(eventOptions, "Only catch 15/15/15 mighty", "event.hundo", true);
            mightyHint = ui.text("", 12, ModeUi.MUTED);
            eventOptions.addView(mightyHint);
            mightyAll.setOnCheckedChangeListener((v, on) -> {
                settings.prefs.edit().putBoolean("event.catchAll", on).apply();
                renderMightyFilters(CheckService.view.running);
            });
            renderMightyFilters(CheckService.view.running);
            setting(eventOptions, "Ball priority for mighty Pokémon", EventSettings.ballNames(settings.prefs.getString("event.balls", "7,3,2,1"))).setOnClickListener(v -> eventBalls());
            String eventBerries = settings.berryNames("event.berries", "706,708,701,705,703");
            setting(eventOptions, "Berry priority for mighty Pokémon", eventBerries.replace(",", " · ")).setOnClickListener(v -> dialogs.berriesDialog(eventBerries, value -> {
                settings.saveEventBerries(value);
                show();
            }));
            section(features, "Wild encounters");
            setting(features, "Only catch", speciesSummary()).setOnClickListener(v -> new PokemonPickerDialog(this, settings.prefs.getString("species", "")).show(value -> {
                settings.prefs.edit().putString("species", value).apply();
                show();
            }));
        } else {
            LinearLayout filters = ui.column();
            if (mode == 3) {
                CompoundButton all = toggle(features, "Catch all", "rocketCatchAll", true);
                features.addView(filters);
                filters.setVisibility(all.isChecked() ? View.GONE : View.VISIBLE);
                all.setOnCheckedChangeListener((v, on) -> {
                    settings.prefs.edit().putBoolean("rocketCatchAll", on).apply();
                    filters.setVisibility(on ? View.GONE : View.VISIBLE);
                });
            } else features.addView(filters);
            String[] names = mode == 3 ? new String[]{"Only catch 15/15/15", "Only catch 0/0/0", "Only catch shiny", "Only catch shiny + 15/15/15", "Only catch 13/13/13 or above"} : new String[]{"Only catch 15/15/15", "Only catch 0/0/0", "Only catch shiny", "Only catch shiny + 15/15/15"};
            for (int i = 0; i < names.length; i++)
                bit(filters, names[i], mode == 3 ? "rocketFilters" : "filters", 1 << i, 0);
        }
        if (mode == 3) {
            setting(features, getString(R.string.rocket_types), rocketTypesSummary()).setOnClickListener(v -> dialogs.rocketTypesDialog(settings.prefs.getInt("rocketTypes", RocketTypes.ALL), value -> {
                settings.prefs.edit().putInt("rocketTypes", value).apply();
                show();
            }));
            check(features, "Use recommended team", "rocketRecommendedTeam", true);
        }
        int q = Math.max(1, Math.min(4, settings.prefs.getInt("quality", 4)));
        setting(features, "Throw quality", ThrowQuality.values()[q - 1].label).setOnClickListener(v -> dialogs.throwsDialog(ThrowQuality.values()[q - 1], value -> {
            settings.prefs.edit().putInt("quality", value.ordinal() + 1).apply();
            show();
        }));
        toggle(features, "Curve ball", "curve", true);
        CompoundButton berries = toggle(features, "Use berries", "berries", true);
        LinearLayout berryOptions = ui.column();
        features.addView(berryOptions);
        setting(berryOptions, mode == 1 ? "Berry priority for wild encounters" : "Berry priority", settings.berryNames().replace(",", " · ")).setOnClickListener(v -> dialogs.berriesDialog(settings.berryNames(), value -> {
            settings.saveBerries(value);
            show();
        }));
        berries.setOnCheckedChangeListener((v, on) -> {
            settings.prefs.edit().putBoolean("berries", on).apply();
            berryOptions.setVisibility(on ? View.VISIBLE : View.GONE);
        });
        berryOptions.setVisibility(berries.isChecked() ? View.VISIBLE : View.GONE);
        check(features, "Remove buddy", "removeBuddy", false);
        if (mode == 1) {
            toggle(features, "Spin PokéStops", "spins", true);
            CompoundButton transfer = toggle(features, "Transfer new catches", "transfer", false);
            LinearLayout options = ui.column();
            features.addView(options);
            options.setPadding(ui.dp(8), 0, 0, ui.dp(12));
            String[] names = {"Keep shiny", "Keep 15/15/15", "Keep Dynamax", "Keep hatched", "Keep background", "Keep shiny + background", "Keep field research encounters"};
            for (int i = 0; i < names.length; i++) bit(options, names[i], "keep", 1 << i, 95);
            check(options, "Keep GO Pass encounters", "keepGoPass", true);
            String kept = settings.prefs.getString("keepSpecies", dev.rootcatch.automation.PokemonSelection.KEEP_DEFAULT);
            int keptCount = dev.rootcatch.automation.PokemonSelection.parse(kept).size();
            setting(options, "Select Pokémon to keep", keptCount == 0 ? "None selected" : keptCount + " selected").setOnClickListener(v -> new PokemonPickerDialog(this, kept, true).show(value -> {
                settings.prefs.edit().putString("keepSpecies", value).apply();
                show();
            }));
            transfer.setOnCheckedChangeListener((v, on) -> {
                settings.prefs.edit().putBoolean("transfer", on).apply();
                options.setVisibility(on ? View.VISIBLE : View.GONE);
            });
            options.setVisibility(transfer.isChecked() ? View.VISIBLE : View.GONE);
        }
        CompoundButton clean = toggle(features, "Clean item bag", "clean", false);
        LinearLayout itemOptions = ui.column();
        features.addView(itemOptions);
        setting(itemOptions, "Item limits", itemSummary()).setOnClickListener(v -> dialogs.itemsDialog(settings.prefs.getString("limits", ""), value -> {
            settings.prefs.edit().putString("limits", value).apply();
            show();
        }));
        clean.setOnCheckedChangeListener((v, on) -> {
            settings.prefs.edit().putBoolean("clean", on).apply();
            itemOptions.setVisibility(on ? View.VISIBLE : View.GONE);
        });
        itemOptions.setVisibility(clean.isChecked() ? View.VISIBLE : View.GONE);
        if (mode == 1) {
            LinearLayout movement = ui.card("Map");
            check(movement, "Double tap to teleport", "farmer.tapTeleport", false);
            farmerOverlay(movement);
            LinearLayout buddy = ui.card("Buddy");
            check(buddy, "Feed buddy", "feedBuddy", false);
            setting(buddy, "Berry priority", settings.buddyBerryNames().replace(",", " · ")).setOnClickListener(v -> dialogs.berriesDialog(settings.buddyBerryNames(), value -> {
                settings.saveBuddyBerries(value);
                show();
            }));
            check(buddy, "Mega Evolve buddy", "megaBuddy", false);
            buddy.addView(ui.text(settings.prefs.getBoolean("removeBuddy", false) ? "Disabled while Remove buddy is enabled" : "Uses the available Mega Evolution with the lowest energy cost", 13, ModeUi.MUTED));
        }
        if (mode == 3) {
            LinearLayout care = ui.card("Team care");
            setting(care, "Potion priority", medicineSummary(false)).setOnClickListener(v -> dialogs.medicineDialog("Potion priority", settings.prefs.getString("rocketPotionOrder", ""), false, value -> {
                settings.prefs.edit().putString("rocketPotionOrder", value).apply();
                show();
            }));
            setting(care, "Revive priority", medicineSummary(true)).setOnClickListener(v -> dialogs.medicineDialog("Revive priority", settings.prefs.getString("rocketReviveOrder", ""), true, value -> {
                settings.prefs.edit().putString("rocketReviveOrder", value).apply();
                show();
            }));
        }
        LinearLayout inventory = ui.card("Inventory tools");
        toggle(inventory, "Show IV names", "showIvNames", true);
        toggle(inventory, "Extended manual transfer", "extendedManualTransfer", false);
        LinearLayout game = ui.card("Game tools");
        toggle(game, "Fast gift opening", "fastGiftOpening", true);
        if (mode != 3) {
            toggle(game, "Auto-open gifts", "autoOpenGifts", false);
            toggle(game, "Auto-send gifts", "autoSendGifts", false);
        }
        toggle(game, "Hide trainer name", "hideTrainerName", true);
        Button engine = ui.button(ui.page, "Engine settings", false);
        edits.add(engine);
        engine.setOnClickListener(v -> engineDialog());
        serviceControls();
        ui.show();
        render();
    }

    private void serviceControls() {
        start = ui.button(ui.controls, "Start service", true);
        start.setOnClickListener(v -> {
            if (CheckService.view.running) {
                startService(new Intent(this, CheckService.class).setAction(CheckService.STOP));
                return;
            }
            try {
                inputError = "";
                settings.config(mode, false);
                PowerManager power = getSystemService(PowerManager.class);
                if (mode == 5 && power != null && !power.isIgnoringBatteryOptimizations(getPackageName()) && !settings.prefs.getBoolean("enh.backgroundPrompted", false)) {
                    settings.prefs.edit().putBoolean("enh.backgroundPrompted", true).apply();
                    pendingStart = mode;
                    try {
                        startActivityForResult(new Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, android.net.Uri.parse("package:" + getPackageName())), 41);
                        return;
                    } catch (ActivityNotFoundException | SecurityException unavailable) {
                        pendingStart = 0;
                    }
                }
                startMode(mode);
            } catch (Exception error) {
                serviceError(error);
            }
        });
        export = ui.button(ui.controls, "Export logs", false);
        export.setOnClickListener(v -> export());
    }

    private void startMode(int selected) {
        settings.config(selected, false);
        getPreferences(0).edit().putInt("mode", selected).apply();
        startForegroundService(new Intent(this, CheckService.class).setAction(CheckService.START).putExtra("mode", selected));
    }

    private void serviceError(Exception error) {
        inputError = error.getMessage();
        if (status != null) status.setText(inputError);
        Toast.makeText(this, inputError, Toast.LENGTH_LONG).show();
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == 41 && pendingStart == 5) {
            int selected = pendingStart;
            pendingStart = 0;
            if (!CheckService.view.running) try {
                startMode(selected);
            } catch (Exception error) {
                serviceError(error);
            }
        }
        if (request == 42) {
            settings.prefs.edit().putBoolean(FarmerActionOverlay.ENABLED, Settings.canDrawOverlays(this)).apply();
            if (mode == 1) show();
        }
    }

    private void farmerOverlay(LinearLayout parent) {
        Switch enabled = ui.toggle(parent, "Show current action over Pokémon GO",
                settings.prefs.getBoolean(FarmerActionOverlay.ENABLED, false) && Settings.canDrawOverlays(this));
        edits.add(enabled);
        enabled.setOnCheckedChangeListener((button, on) -> {
            if (!on || Settings.canDrawOverlays(this)) {
                settings.prefs.edit().putBoolean(FarmerActionOverlay.ENABLED, on).apply();
                return;
            }
            try {
                startActivityForResult(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        android.net.Uri.fromParts("package", getPackageName(), null)), 42);
            } catch (ActivityNotFoundException | SecurityException unavailable) {
                enabled.setChecked(false);
                Toast.makeText(this, "Android overlay settings are unavailable", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void open(int selected) {
        mode = selected;
        getPreferences(0).edit().putInt("mode", mode).apply();
        show();
    }

    private void render() {
        if (status == null || mode == 7 || mode == 8) return;
        if (mode == 6 && raidRemaining != null)
            set(raidRemaining, RaidProgress.remaining(settings.prefs) + " target victories remaining");
        if (mode == 6 && raidLocationClock != null) {
            RaidLocations.Location city = RaidLocations.get(RaidLocationPrefs.selected(settings.prefs));
            set(raidLocationClock, RaidTime.local(city) + "\n" + RaidTime.zone(city));
            RaidTime.refresh();
            if (raidCooldown != null) renderRaidCooldown(city);
        }
        CheckService.View value = CheckService.view;
        var t = settings.totals(mode);
        set(status, value.running || inputError.isEmpty() ? value.status : inputError);
        if (mode != 5) set(details, value.running ? value.details : "");
        long[] values = mode == 5 ? new long[]{t.encounters, t.caught, t.spun, t.shinies, t.xp, t.stardust} : mode == 1 ? new long[]{t.caught, t.spun, t.transferred, t.discarded, t.xp, t.stardust} : new long[]{mode == 3 || mode == 6 ? t.spun : t.encounters, t.caught, t.shinies, t.discarded, t.xp, t.stardust};
        if (mode != 5) {
            long seconds = settings.elapsed(mode) / 1000;
            set(elapsed, String.format(Locale.US, "%02d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60));
            for (int i = 0; i < 6; i++) set(metrics[i], String.format(Locale.US, "%,d", values[i]));
        }
        set(start, value.running ? "Stop service" : "Start service");
        if (clear != null) clear.setEnabled(!value.running);
        for (View edit : edits)
            if (edit != mightyShiny && edit != mightyHundo) edit.setEnabled(!value.running);
        renderMightyFilters(value.running);
    }

    private void renderMightyFilters(boolean running) {
        if (mightyAll == null) return;
        boolean all = mightyAll.isChecked();
        mightyShiny.setEnabled(!running && !all);
        mightyHundo.setEnabled(!running && !all);
        set(mightyHint, all ? "Catches every selected mighty Pokémon" : "Matches either selected condition · Mighty Pokémon only");
    }

    private static void set(TextView view, String value) {
        if (view == null) return;
        if (!view.getText().toString().equals(value)) view.setText(value);
    }

    private void renderRaidCooldown(RaidLocations.Location city) {
        RaidActionHistory.Action action = RaidActionHistory.read(getSharedPreferences("raid-history", 0));
        if (action == null) {
            set(raidCooldown, "No capture actions recorded");
            return;
        }
        long now = RaidTime.now();
        String at = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.US).format(java.time.Instant.ofEpochMilli(action.at).atZone(city.zone));
        String text = "Last action: " + at + "\n" + city.timezone + "\n" + String.format(Locale.US, "%.6f, %.6f", action.latitude, action.longitude);
        if (now >= 0) {
            long elapsed = Math.max(0, now - action.at);
            RaidSearchArea area = new RaidSearchArea(RaidLocationPrefs.reference(settings.prefs, city.id), RaidLocationPrefs.radius(settings.prefs, city.id));
            long wait = RaidCooldown.remainingMillis(RaidFeed.distanceMeters(action.latitude, action.longitude, area.latitude, area.longitude), now - action.at);
            text += "\nElapsed: " + raidDuration(elapsed) + "\nCooldown to reference: " + (wait == 0 ? "Ready" : raidDuration(wait));
        } else text += "\nSynchronizing time…";
        set(raidCooldown, text);
    }

    private static String raidDuration(long milliseconds) {
        long seconds = (milliseconds + 999) / 1000;
        return String.format(Locale.US, "%02d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60);
    }

    private CheckBox check(LinearLayout parent, String title, String key, boolean fallback) {
        CheckBox b = ui.check(parent, title, settings.prefs.getBoolean(key, fallback));
        edits.add(b);
        b.setOnCheckedChangeListener((v, on) -> settings.prefs.edit().putBoolean(key, on).apply());
        return b;
    }

    private CompoundButton toggle(LinearLayout parent, String title, String key, boolean fallback) {
        Switch b = ui.toggle(parent, title, settings.prefs.getBoolean(key, fallback));
        edits.add(b);
        b.setOnCheckedChangeListener((v, on) -> settings.prefs.edit().putBoolean(key, on).apply());
        return b;
    }

    private CheckBox bit(LinearLayout parent, String title, String key, int bit, int fallback) {
        CheckBox b = ui.check(parent, title, (settings.prefs.getInt(key, fallback) & bit) != 0);
        edits.add(b);
        b.setOnCheckedChangeListener((v, on) -> {
            int n = settings.prefs.getInt(key, fallback);
            settings.prefs.edit().putInt(key, on ? n | bit : n & ~bit).apply();
        });
        return b;
    }

    private Button setting(LinearLayout parent, String label, String value) {
        Button b = ui.button(parent, label + "\n" + value, false);
        edits.add(b);
        return b;
    }

    private String speciesSummary() {
        int n = dev.rootcatch.automation.PokemonSelection.parse(settings.prefs.getString("species", "")).size();
        return n == 0 ? "All Pokémon" : n + " selected";
    }

    private String rocketTypesSummary() {
        int mask = settings.prefs.getInt("rocketTypes", RocketTypes.ALL), n = Integer.bitCount(mask & RocketTypes.ALL);
        return mask == RocketTypes.ALL ? getString(R.string.all_regular_grunts) : getResources().getQuantityString(R.plurals.rocket_types_selected, n, n);
    }

    private String medicineSummary(boolean revives) {
        int[] ids = RocketCareOrder.parse(settings.prefs.getString(revives ? "rocketReviveOrder" : "rocketPotionOrder", ""), revives);
        if (ids.length == 0) return "Automatic";
        java.util.ArrayList<String> names = new java.util.ArrayList<>();
        for (int id : ids)
            for (ItemCatalog.Entry item : ItemCatalog.ENTRIES)
                if (item.id() == id) names.add(item.label());
        return String.join(" · ", names);
    }

    private String itemSummary() {
        String text = settings.prefs.getString("limits", "");
        return text.isBlank() ? "Not configured" : text.split(",").length + " item types";
    }

    private void export() {
        export.setEnabled(false);
        export.setText("Exporting…");
        new Thread(() -> {
            String result;
            try {
                CheckLog.export(this);
                result = "Saved to Downloads/SilphMod";
            } catch (Exception error) {
                result = error.getMessage();
            }
            String message = result;
            runOnUiThread(() -> {
                export.setEnabled(true);
                export.setText("Export logs");
                Toast.makeText(this, message == null ? "Export failed" : message, Toast.LENGTH_LONG).show();
            });
        }, "silph-export").start();
    }

    private void engineDialog() {
        Dialog dialog = new Dialog(this, R.style.SettingsDialogTheme);
        LinearLayout page = ui.column();
        page.setPadding(ui.dp(22), ui.dp(20), ui.dp(22), ui.dp(20));
        page.setBackgroundColor(ModeUi.BG);
        page.addView(ui.text("Engine settings", 23, ModeUi.TEXT));
        LinkedHashMap<String, EditText> inputs = new LinkedHashMap<>();
        if (mode != 6) input(page, inputs, "delay", "Action interval (ms)", 100);
        if (mode == 1) {
            input(page, inputs, "catchesMax", "Maximum catches", 4800);
            input(page, inputs, "spinsMax", "Maximum spins", 2400);
        } else if (mode == 3) input(page, inputs, "rocketsMax", "Maximum Rockets", 700);
        else if (mode == 2) input(page, inputs, "encountersMax", "Maximum encounters", 1000);
        boolean proximityAvailable = ProximityScreen.supported(this);
        Switch proximity = ui.toggle(page, "Screen off by proximity or face down", settings.prefs.getBoolean("engine.proximity." + mode, false));
        proximity.setEnabled(proximityAvailable);
        if (!proximityAvailable)
            page.addView(ui.text("Not available on this device", 13, ModeUi.MUTED));
        Switch light = mode == 6 ? ui.toggle(page, "Lightweight graphics", settings.prefs.getBoolean("raid.lightGraphics", false)) : null;
        if (mode == 6)
            page.addView(ui.text("Reduces scenery detail and render resolution", 13, ModeUi.MUTED));
        EditText location = new EditText(this);
        if (mode == 3) {
            page.addView(ui.text("Last cooldown location", 14, ModeUi.MUTED));
            location.setSingleLine(true);
            location.setTextColor(ModeUi.TEXT);
            location.setInputType(InputType.TYPE_CLASS_TEXT);
            location.setHint("Latitude,longitude (optional)");
            location.setText(settings.prefs.getString("rocketCooldownLocation", ""));
            page.addView(location);
        }
        ui.button(page, "Save", true).setOnClickListener(v -> {
            try {
                var editor = settings.prefs.edit().putBoolean("engine.proximity." + mode, proximityAvailable && proximity.isChecked());
                for (var pair : inputs.entrySet()) {
                    int n = Integer.parseInt(pair.getValue().getText().toString());
                    if (pair.getKey().equals("delay") ? (n < 100 || n > 3000) : (n < 1 || n > 50000))
                        throw new IllegalArgumentException("Invalid value");
                    editor.putInt(pair.getKey(), n);
                }
                if (mode == 3) {
                    String value = location.getText().toString().trim();
                    if (!value.isEmpty()) dev.rootcatch.ugphone.KecleonFeed.parseCoordinates(value);
                    editor.putString("rocketCooldownLocation", value);
                }
                if (mode == 6 && light != null)
                    editor.putBoolean("raid.lightGraphics", light.isChecked());
                editor.apply();
                inputError = "";
                dialog.dismiss();
            } catch (Exception error) {
                Toast.makeText(this, "Invalid value", Toast.LENGTH_SHORT).show();
            }
        });
        ui.button(page, "Cancel", false).setOnClickListener(v -> dialog.dismiss());
        dialog.setContentView(page);
        dialog.show();
        if (dialog.getWindow() != null)
            dialog.getWindow().setLayout(Math.min(getResources().getDisplayMetrics().widthPixels - ui.dp(32), ui.dp(420)), -2);
    }

    private void input(LinearLayout page, Map<String, EditText> inputs, String key, String title, int fallback) {
        page.addView(ui.text(title, 14, ModeUi.MUTED));
        EditText edit = new EditText(this);
        edit.setSingleLine(true);
        edit.setInputType(InputType.TYPE_CLASS_NUMBER);
        edit.setTextColor(ModeUi.TEXT);
        edit.setText(Integer.toString(settings.prefs.getInt(key, fallback)));
        edit.setContentDescription(title);
        page.addView(edit);
        inputs.put(key, edit);
    }

    private LinearLayout homeTile(String title, String subtitle, int colour) {
        LinearLayout tile = ui.column();
        android.graphics.drawable.GradientDrawable shape =
                new android.graphics.drawable.GradientDrawable();
        shape.setColor(ModeUi.PANEL);
        shape.setCornerRadius(ui.dp(18));
        shape.setStroke(ui.dp(1), ModeUi.LINE);
        tile.setBackground(shape);
        tile.setPadding(ui.dp(14), ui.dp(14), ui.dp(14), ui.dp(16));

        View dot = new View(this);
        android.graphics.drawable.GradientDrawable circle =
                new android.graphics.drawable.GradientDrawable();
        circle.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        circle.setColor(colour);
        dot.setBackground(circle);
        tile.addView(dot, new LinearLayout.LayoutParams(ui.dp(30), ui.dp(30)));

        TextView name = ui.text(title, 17, ModeUi.TEXT);
        name.setTypeface(null, android.graphics.Typeface.BOLD);
        name.setPadding(0, ui.dp(8), 0, 0);
        tile.addView(name);
        tile.addView(ui.text(subtitle, 12, ModeUi.MUTED));
        return tile;
    }

    private void settingsScreen() {
        LinearLayout engine = ui.card("ENGINE");
        setting(engine, "Action delay", settings.prefs.getInt("delay", 100) + " ms")
                .setOnClickListener(v -> askDelay());
        engine.addView(ui.text("Wait between game actions. Higher is slower but gentler.",
                14, ModeUi.MUTED));
        setting(engine, "Account grid columns",
                String.valueOf(settings.prefs.getInt("gridCols", 3)))
                .setOnClickListener(v -> askColumns("gridCols", 3));
        setting(engine, "Home grid columns",
                String.valueOf(settings.prefs.getInt("homeCols", 2)))
                .setOnClickListener(v -> askColumns("homeCols", 2));

        LinearLayout theme = ui.card("THEME");
        int themeMode = settings.prefs.getInt("themeMode", 1);
        setting(theme, "Appearance", ModeUi.THEME_NAMES[Math.max(0, Math.min(2, themeMode))])
                .setOnClickListener(v -> askTheme());
        int accentIdx = settings.prefs.getInt("accentIdx", 0);
        setting(theme, "Accent",
                ModeUi.ACCENT_NAMES[Math.max(0, Math.min(ModeUi.ACCENT_NAMES.length - 1, accentIdx))])
                .setOnClickListener(v -> askAccent());

        LinearLayout backup = ui.card("BACKUP");
        backup.addView(ui.text("Save your settings to a file and restore them after a reinstall.",
                14, ModeUi.MUTED));
        ui.button(backup, "Export settings", false).setOnClickListener(v -> exportSettings());
        ui.button(backup, "Import settings", false).setOnClickListener(v -> importSettings());

        LinearLayout about = ui.card("ABOUT");
        about.addView(ui.text("SilphMod " + BuildConfig.VERSION_NAME, 17, ModeUi.TEXT));
        about.addView(ui.text("build " + BuildConfig.BUILD_RUN + " \u00b7 " + BuildConfig.GIT_SHA,
                13, ModeUi.MUTED));
        about.addView(ui.text("Pokemon GO 0.439.0", 13, ModeUi.MUTED));
    }

    private void askDelay() {
        EditText field = new EditText(this);
        field.setInputType(InputType.TYPE_CLASS_NUMBER);
        field.setText(String.valueOf(settings.prefs.getInt("delay", 100)));
        new AlertDialog.Builder(this).setTitle("Action delay (ms)").setView(field)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", (dialog, which) -> {
                    int value = 100;
                    try {
                        value = Integer.parseInt(field.getText().toString().trim());
                    } catch (Exception ignored) {
                    }
                    if (value < 100) value = 100;
                    if (value > 3000) value = 3000;
                    settings.prefs.edit().putInt("delay", value).apply();
                    show();
                }).show();
    }

    private void askTheme() {
        new AlertDialog.Builder(this).setTitle("Appearance")
                .setSingleChoiceItems(ModeUi.THEME_NAMES, settings.prefs.getInt("themeMode", 1),
                        (dialog, which) -> {
                            settings.prefs.edit().putInt("themeMode", which).apply();
                            ModeUi.theme(this);
                            getWindow().setStatusBarColor(ModeUi.BG);
                            getWindow().setNavigationBarColor(ModeUi.BG);
                            show();
                            dialog.dismiss();
                        })
                .setNegativeButton("Cancel", null).show();
    }

    private void askAccent() {
        new AlertDialog.Builder(this).setTitle("Accent")
                .setSingleChoiceItems(ModeUi.ACCENT_NAMES, settings.prefs.getInt("accentIdx", 0),
                        (dialog, which) -> {
                            settings.prefs.edit().putInt("accentIdx", which).apply();
                            ModeUi.theme(this);
                            show();
                            dialog.dismiss();
                        })
                .setNegativeButton("Cancel", null).show();
    }

    private void exportSettings() {
        new Thread(() -> {
            String message;
            try {
                java.io.File file = SettingsBackup.export(this, settings.prefs);
                message = "Saved to\n" + file.getAbsolutePath();
            } catch (Exception error) {
                message = "Export failed: " + error;
            }
            String text = message;
            runOnUiThread(() -> {
                if (isFinishing()) return;
                new AlertDialog.Builder(this).setTitle("Export settings").setMessage(text)
                        .setPositiveButton("Close", null).show();
            });
        }, "silph-backup").start();
    }

    private void importSettings() {
        new AlertDialog.Builder(this).setTitle("Import settings")
                .setMessage("Replaces the current settings with the saved file.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Import", (dialog, which) -> new Thread(() -> {
                    String message;
                    try {
                        int count = SettingsBackup.restore(this, settings.prefs);
                        message = "Restored " + count + " settings.";
                    } catch (Exception error) {
                        message = "Import failed: " + error;
                    }
                    String text = message;
                    runOnUiThread(() -> {
                        if (isFinishing()) return;
                        ModeUi.theme(this);
                        show();
                        new AlertDialog.Builder(this).setTitle("Import settings").setMessage(text)
                                .setPositiveButton("Close", null).show();
                    });
                }, "silph-restore").start())
                .show();
    }

    private static boolean switchWorked(String result) {
        return result.isEmpty() || result.contains("Events injected") || result.contains("Switched");
    }

    private String switchMessage(String result) {
        if (switchWorked(result))
            return "Switched. The game is starting.";
        if (result.contains("No such file or directory") && result.contains("pokemongo"))
            return "The game's data folder was not found.\n\n"
                    + "Pokemon GO may not be installed, or it is installed under a different "
                    + "package name.\n\nCheck in Termux:\n"
                    + "su -c \"ls -ld /data/data/com.nianticlabs.pokemongo\"";
        if (result.contains("Permission denied"))
            return "Root access was refused while swapping the data folder.";
        String[] lines = result.split("\n");
        StringBuilder tail = new StringBuilder();
        for (int i = Math.max(0, lines.length - 4); i < lines.length; i++)
            tail.append(lines[i]).append('\n');
        return tail.toString().trim();
    }

    private void askColumns(String key, int fallback) {
        EditText field = new EditText(this);
        field.setInputType(InputType.TYPE_CLASS_NUMBER);
        field.setText(String.valueOf(settings.prefs.getInt(key, fallback)));
        new AlertDialog.Builder(this).setTitle("Columns (1 to 4)").setView(field)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", (dialog, which) -> {
                    int value = fallback;
                    try {
                        value = Integer.parseInt(field.getText().toString().trim());
                    } catch (Exception ignored) {
                    }
                    settings.prefs.edit().putInt(key, Math.max(1, Math.min(4, value))).apply();
                    show();
                }).show();
    }

    private void accountsScreen() {
        LinearLayout head = ui.card("ACCOUNTS");
        TextView hint = ui.text("Looking for accounts\u2026", 14, ModeUi.MUTED);
        head.addView(hint);
        String previous = settings.prefs.getString("prevAccount", "");
        if (!previous.isEmpty() && !previous.equals(accountsOpen)) {
            ui.button(head, "\u21ba  Swap back to " + previous, false)
                    .setOnClickListener(v -> confirmLoad(previous));
        }
        EditText search = new EditText(this);
        search.setHint("Search accounts");
        search.setSingleLine(true);
        search.setText(accountsQuery);
        search.setTextColor(ModeUi.TEXT);
        search.setHintTextColor(ModeUi.MUTED);
        android.graphics.drawable.GradientDrawable field =
                new android.graphics.drawable.GradientDrawable();
        field.setColor(ModeUi.BG);
        field.setCornerRadius(ui.dp(12));
        field.setStroke(ui.dp(1), ModeUi.LINE);
        search.setBackground(field);
        search.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(10));
        search.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence text, int start, int count, int after) {
            }

            public void onTextChanged(CharSequence text, int start, int before, int count) {
            }

            public void afterTextChanged(android.text.Editable text) {
                accountsQuery = text.toString().trim();
                renderAccounts();
            }
        });
        head.addView(search);
        ui.space(ui.page, 8);
        LinearLayout actions = ui.card("MANAGE");
        ui.button(actions, "Save current account", true).setOnClickListener(v -> askSaveName());
        ui.button(actions, "Refresh", false).setOnClickListener(v -> show());
        LinearLayout card = ui.card("SAVED ACCOUNTS");
        accountsGrid = card;
        new Thread(() -> {
            PogoAccounts.Snapshot snapshot = PogoAccounts.snapshot();
            accountsScript = snapshot.script;
            accountsOpen = snapshot.open;
            accountsPkg = snapshot.pkg;
            runOnUiThread(() -> {
                if (isFinishing() || mode != 8) return;
                if (!snapshot.ready()) {
                    hint.setText("pogoswitch script not found.\n\n" + snapshot.summary());
                    return;
                }
                accountsAll.clear();
                accountsAll.addAll(snapshot.accounts);
                hint.setText(accountsAll.isEmpty()
                        ? "No saved accounts yet. Use Save current account."
                        : accountsAll.size() + (accountsAll.size() == 1 ? " account saved" : " accounts saved"));
                renderAccounts();
            });
        }, "silph-accounts").start();
    }

    private void renderAccounts() {
        if (accountsGrid == null) return;
        accountsGrid.removeAllViews();
        String query = accountsQuery.toLowerCase(Locale.US);
        List<PogoAccounts.Account> shown = new ArrayList<>();
        for (PogoAccounts.Account account : accountsAll)
            if (query.isEmpty() || account.name.toLowerCase(Locale.US).contains(query))
                shown.add(account);
        if (shown.isEmpty()) {
            accountsGrid.addView(ui.text(accountsAll.isEmpty() ? "No saved accounts yet."
                    : "No account matches \"" + accountsQuery + "\"", 14, ModeUi.MUTED));
            return;
        }
        LinearLayout row = null;
        int columns = Math.max(1, Math.min(4, settings.prefs.getInt("gridCols", 3)));
        for (int i = 0; i < shown.size(); i++) {
            if (i % columns == 0) {
                row = ui.row();
                accountsGrid.addView(row);
            }
            {
                    PogoAccounts.Account account = shown.get(i);
                    LinearLayout tile = ui.column();
                    tile.setGravity(Gravity.CENTER_HORIZONTAL);
                    android.graphics.drawable.GradientDrawable shape =
                            new android.graphics.drawable.GradientDrawable();
                    shape.setColor(ModeUi.PANEL);
                    shape.setCornerRadius(ui.dp(16));
                    shape.setStroke(ui.dp(account.current ? 2 : 1),
                            account.current ? ModeUi.ACCENT : ModeUi.LINE);
                    tile.setBackground(shape);
                    tile.setPadding(ui.dp(6), ui.dp(10), ui.dp(6), ui.dp(10));

                    TextView avatar = new TextView(this);
                    avatar.setText(account.initial());
                    avatar.setTextColor(0xffffffff);
                    avatar.setTextSize(18);
                    avatar.setGravity(Gravity.CENTER);
                    android.graphics.drawable.GradientDrawable circle =
                            new android.graphics.drawable.GradientDrawable();
                    circle.setShape(android.graphics.drawable.GradientDrawable.OVAL);
                    circle.setColor(account.color());
                    avatar.setBackground(circle);
                    LinearLayout.LayoutParams avatarParams =
                            new LinearLayout.LayoutParams(ui.dp(44), ui.dp(44));
                    tile.addView(avatar, avatarParams);

                    TextView title = ui.text(account.name, 13, ModeUi.TEXT);
                    title.setGravity(Gravity.CENTER);
                    title.setMaxLines(1);
                    tile.addView(title);
                    TextView when = ui.text(account.when(), 11, ModeUi.MUTED);
                    when.setGravity(Gravity.CENTER);
                    tile.addView(when);
                    if (account.current) {
                        TextView live = ui.text("\u2713 open now", 11, ModeUi.ACCENT);
                        live.setGravity(Gravity.CENTER);
                        tile.addView(live);
                    }

                    LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -2, 1f);
                    int gap = ui.dp(3);
                    params.setMargins(gap, gap, gap, gap);
                    tile.setLayoutParams(params);
                    row.addView(tile);
                    tile.setOnClickListener(v -> confirmLoad(account.name));
                    tile.setOnLongClickListener(v -> {
                        askDelete(account.name);
                        return true;
                    });
            }
        }
    }

    private void askDelete(String name) {
        new AlertDialog.Builder(this).setTitle("Delete " + name + "?")
                .setMessage("The saved copy of this account is removed. The account itself is not affected.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete", (dialog, which) -> new Thread(() -> {
                    String result = PogoAccounts.call(accountsPkg, accountsScript, "delete", name);
                    runOnUiThread(() -> {
                        if (isFinishing()) return;
                        if (!result.isEmpty())
                            new AlertDialog.Builder(this).setTitle("Delete " + name)
                                    .setMessage(result).setPositiveButton("Close", null).show();
                        show();
                    });
                }, "silph-accounts-delete").start())
                .show();
    }

    private void confirmLoad(String name) {
        if (CheckService.view.running) {
            new AlertDialog.Builder(this).setTitle("Session running")
                    .setMessage("Stop the SilphMod session first.\n\n" +
                            "Switching closes the game and swaps its data, which the running " +
                            "session would fight.")
                    .setPositiveButton("Close", null).show();
            return;
        }
        new AlertDialog.Builder(this).setTitle("Switch to " + name + "?")
                .setMessage("The game will be closed, its data swapped, then reopened.\n\n" +
                        "Stop the SilphMod session first if it is running.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Switch", (dialog, which) -> {
                    if (!accountsOpen.isEmpty())
                        settings.prefs.edit().putString("prevAccount", accountsOpen).apply();
                    String result = PogoAccounts.call(accountsPkg, accountsScript, "load", name);
                    if (switchWorked(result)) {
                        Toast.makeText(this, "Switched to " + name, Toast.LENGTH_SHORT).show();
                        show();
                    } else {
                        new AlertDialog.Builder(this).setTitle("Switch to " + name)
                                .setMessage(switchMessage(result))
                                .setPositiveButton("Close", null).show();
                    }
                }).show();
    }

    private void askSaveName() {
        EditText field = new EditText(this);
        field.setHint("account name");
        field.setInputType(InputType.TYPE_CLASS_TEXT);
        new AlertDialog.Builder(this).setTitle("Save current account").setView(field)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", (dialog, which) -> {
                    String name = field.getText().toString().trim();
                    if (name.isEmpty() || name.contains("/") || name.contains(" ")) {
                        new AlertDialog.Builder(this).setTitle("Save account")
                                .setMessage("Use a name without spaces or slashes.")
                                .setPositiveButton("Close", null).show();
                        return;
                    }
                    String result = PogoAccounts.call(accountsPkg, accountsScript, "save", name);
                    new AlertDialog.Builder(this).setTitle("Saved " + name)
                            .setMessage(result.isEmpty() ? "Done" : result)
                            .setPositiveButton("Close", null).show();
                }).show();
    }

    private void raidSettings() {
        SettingsDialogs dialogs = new SettingsDialogs(this);
        LinearLayout features = ui.card("Raid settings");
        check(features, "Fix error 12", "raid.fixLocation", settings.prefs.getBoolean("fixLocation", false));
        RaidTime.init(this);
        RaidTime.refresh();
        RaidLocations.Location city = RaidLocations.get(RaidLocationPrefs.selected(settings.prefs));
        LinearLayout countries = ui.card("Raid plan");
        setting(countries, "Raid location", city.flag + "  " + city.name + " · " + city.country).setOnClickListener(v -> new RaidLocationsDialog(this, settings.prefs).show(this::show));
        raidLocationClock = ui.text("", 13, ModeUi.MUTED);
        countries.addView(raidLocationClock);
        int targets = RaidTargetPlan.parse(settings.prefs.getString("raid.targets", "")).limits.size();
        setting(countries, "Select raid targets", targets == 0 ? "None selected" : targets + " selected").setOnClickListener(v -> new RaidTargetsDialog(this, settings.prefs).show(this::show));
        raidRemaining = ui.text("", 14, ModeUi.ACCENT);
        countries.addView(raidRemaining);
        ui.button(countries, "Lobby & limits", false).setOnClickListener(v -> raidLimits());
        LinearLayout cooldown = ui.card("Cooldown");
        raidCooldown = ui.text("", 14, ModeUi.TEXT);
        raidCooldown.setTextIsSelectable(true);
        cooldown.addView(raidCooldown);
        elapsed = ui.text("00:00:00", 16, ModeUi.MUTED);
        ui.page.addView(elapsed);
        details = ui.text("", 13, ModeUi.MUTED);
        ui.page.addView(details);
        String[] labels = {"Raids", "Catches", "Shinies", "Items deleted", "XP", "Stardust"};
        for (int row = 0; row < 3; row++) {
            LinearLayout line = ui.row();
            ui.page.addView(line);
            for (int col = 0; col < 2; col++)
                metrics[row * 2 + col] = ui.metric(line, labels[row * 2 + col]);
        }
        clear = ui.button(ui.page, "Clear statistics", false);
        clear.setOnClickListener(v -> {
            if (CheckService.view.running) return;
            settings.save(6, new NativeSessionState.Totals());
            settings.prefs.edit().putLong("stats6.elapsed", 0).apply();
            NativeRaidHost.clear(this);
            render();
        });
        LinearLayout capture = ui.card("Catch filters");
        CompoundButton all = check(capture, "Catch all", "raid.catchAll", true);
        String[] filters = {"Only catch 15/15/15", "Only catch background", "Only catch shiny", "Only catch shiny + 15/15/15", "Only catch shiny + background"};
        CompoundButton[] choices = new CompoundButton[filters.length];
        boolean[] changing = {false};
        for (int i = 0; i < filters.length; i++) {
            int bit = 1 << i;
            choices[i] = bit(capture, filters[i], "raid.filters", bit, 0);
            choices[i].setChecked(!all.isChecked() && (settings.prefs.getInt("raid.filters", 0) & bit) != 0);
            choices[i].setOnCheckedChangeListener((v, on) -> {
                if (changing[0]) return;
                int mask = settings.prefs.getInt("raid.filters", 0);
                mask = on ? mask | bit : mask & ~bit;
                changing[0] = true;
                all.setChecked(mask == 0);
                changing[0] = false;
                settings.prefs.edit().putInt("raid.filters", mask).putBoolean("raid.catchAll", mask == 0).apply();
            });
        }
        all.setOnCheckedChangeListener((v, on) -> {
            if (changing[0]) return;
            changing[0] = true;
            if (on) {
                for (CompoundButton choice : choices) choice.setChecked(false);
                settings.prefs.edit().putInt("raid.filters", 0).putBoolean("raid.catchAll", true).apply();
            } else if (settings.prefs.getInt("raid.filters", 0) == 0) all.setChecked(true);
            else settings.prefs.edit().putBoolean("raid.catchAll", false).apply();
            changing[0] = false;
        });
        int quality = Math.max(1, Math.min(4, settings.prefs.getInt("raid.quality", 4)));
        setting(capture, "Throw quality", ThrowQuality.values()[quality - 1].label).setOnClickListener(v -> dialogs.throwsDialog(ThrowQuality.values()[quality - 1], value -> {
            settings.prefs.edit().putInt("raid.quality", value.ordinal() + 1).apply();
            show();
        }));
        check(capture, "Curve ball", "raid.curve", true);
        check(capture, "Use berries", "raid.berries", true);
        String order = settings.berryNames("raid.berriesOrder", "706,708,701,705,703");
        setting(capture, "Berry priority", order.replace(",", " · ")).setOnClickListener(v -> dialogs.berriesDialog(order, value -> {
            settings.saveRaidBerries(value);
            show();
        }));
        LinearLayout transfers = ui.card("Transfers");
        check(transfers, "Transfer new catches", "raid.transfer", false);
        bit(transfers, "Keep shiny", "raid.keep", 1, settings.prefs.getInt("keep", 95));
        bit(transfers, "Keep 15/15/15", "raid.keep", 2, settings.prefs.getInt("keep", 95));
        bit(transfers, "Keep background", "raid.keep", 16, settings.prefs.getInt("keep", 95));
        bit(transfers, "Keep shiny + background", "raid.keep", 32, settings.prefs.getInt("keep", 95));
        Button engine = ui.button(ui.page, "Engine settings", false);
        edits.add(engine);
        engine.setOnClickListener(v -> engineDialog());
    }

    private void raidLimits() {
        new RaidLimitsDialog(this, settings.prefs).show(this::show);
    }

    private void enhancerSettings(SettingsDialogs dialogs) {
        LinearLayout features = ui.card("Features");
        check(features, "Fix error 12", "enh.fixLocation", settings.prefs.getBoolean("fixLocation", false));
        LinearLayout capture = ui.card("Capture assistance");
        capture.addView(ui.text("Open a Pokémon and throw normally to use your selected assistance", 14, ModeUi.MUTED));
        toggle(capture, "Encounter IVs & level", "enh.encounterInfo", true);
        toggle(capture, "Fast catch", "enh.fastCatch", true);
        toggle(capture, "Short encounter intro", "enh.skipIntro", true);
        toggle(capture, "Assist aim", "enh.aimAssist", true);
        toggle(capture, "Throw assistance", "enh.throwAssist", true);
        int q = Math.max(1, Math.min(4, settings.prefs.getInt("enh.quality", 4)));
        setting(capture, "Throw quality", ThrowQuality.values()[q - 1].label).setOnClickListener(v -> dialogs.throwsDialog(ThrowQuality.values()[q - 1], value -> {
            settings.prefs.edit().putInt("enh.quality", value.ordinal() + 1).apply();
            show();
        }));
        toggle(capture, "Curve ball", "enh.curve", true);
        toggle(capture, "Use berries", "enh.berries", false);
        setting(capture, "Berry priority", settings.berryNames("enh.berriesOrder", "701,705,703").replace(",", " · ")).setOnClickListener(v -> dialogs.berriesDialog(settings.berryNames("enh.berriesOrder", "701,705,703"), value -> {
            settings.saveEnhancerBerries(value, false);
            show();
        }));
        LinearLayout battle = ui.card("Rocket assistance");
        toggle(battle, "AutoRocket", "enh.autoRocket", false);
        battle.addView(ui.text("Open a regular grunt to battle, catch its shadow Pokémon and heal the team", 14, ModeUi.MUTED));
        check(battle, "Use recommended team", "enh.recommendedTeam", true);
        LinearLayout raid = ui.card("Raid assistance");
        toggle(raid, "AutoRaid", "enh.autoRaid", false);
        raid.addView(ui.text("Choose your team and start a normal raid. Attacks and charged-attack dodges are automatic.", 14, ModeUi.MUTED));
        check(raid, "Heal raid team after battle", "enh.healRaidTeam", false);
        LinearLayout transfers = ui.card("Transfers");
        CompoundButton transfer = toggle(transfers, "Transfer new catches", "enh.transfer", false);
        LinearLayout options = ui.column();
        transfers.addView(options);
        String[] names = {"Keep shiny", "Keep 15/15/15", "Keep Dynamax", "Keep hatched", "Keep background", "Keep shiny + background", "Keep field research encounters"};
        for (int i = 0; i < names.length; i++) bit(options, names[i], "enh.keep", 1 << i, 95);
        check(options, "Keep GO Pass encounters", "enh.keepGoPass", true);
        String kept = settings.prefs.getString("enh.keepSpecies", dev.rootcatch.automation.PokemonSelection.KEEP_DEFAULT);
        int count = dev.rootcatch.automation.PokemonSelection.parse(kept).size();
        setting(options, "Select Pokémon to keep", count == 0 ? "None selected" : count + " selected").setOnClickListener(v -> new PokemonPickerDialog(this, kept, true).show(value -> {
            settings.prefs.edit().putString("enh.keepSpecies", value).apply();
            show();
        }));
        options.addView(ui.text("Legendary, Mythical and Ultra Beast Pokémon are always kept", 13, ModeUi.MUTED));
        transfer.setOnCheckedChangeListener((v, on) -> {
            settings.prefs.edit().putBoolean("enh.transfer", on).apply();
            options.setVisibility(on ? View.VISIBLE : View.GONE);
        });
        options.setVisibility(transfer.isChecked() ? View.VISIBLE : View.GONE);
        LinearLayout buddy = ui.card("Buddy");
        CompoundButton remove = check(buddy, "Remove buddy", "enh.removeBuddy", false);
        remove.setOnCheckedChangeListener((v, on) -> {
            settings.prefs.edit().putBoolean("enh.removeBuddy", on).apply();
            show();
        });
        CompoundButton feed = check(buddy, "Feed buddy", "enh.feedBuddy", false);
        feed.setEnabled(!remove.isChecked());
        setting(buddy, "Berry priority", settings.berryNames("enh.buddyBerriesOrder", "703,701,705").replace(",", " · ")).setOnClickListener(v -> dialogs.berriesDialog(settings.berryNames("enh.buddyBerriesOrder", "703,701,705"), value -> {
            settings.saveEnhancerBerries(value, true);
            show();
        }));
        CompoundButton mega = check(buddy, "Mega Evolve buddy", "enh.megaBuddy", false);
        mega.setEnabled(!remove.isChecked());
        LinearLayout movement = ui.card("Map");
        toggle(movement, "Double tap to teleport", "enh.tapTeleport", false);
        movement.addView(ui.text("Double tap the map ground to move with your configured joystick", 14, ModeUi.MUTED));
        LinearLayout inventory = ui.card("Inventory tools");
        toggle(inventory, "Show IV names", "enh.showIvNames", true);
        toggle(inventory, "Extended manual transfer", "enh.extendedManualTransfer", false);
        LinearLayout game = ui.card("Game tools");
        toggle(game, "Skip scenes", "enh.skipScenes", true);
        toggle(game, "Hide trainer name", "enh.hideTrainerName", true);
        toggle(game, "Fast gift opening", "enh.fastGiftOpening", true);
        toggle(game, "Auto-open gifts", "enh.autoOpenGifts", false);
        toggle(game, "Auto-send gifts", "enh.autoSendGifts", false);

    }
}
