package de.flyingfinger.glyphwork.api;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.jspecify.annotations.Nullable;

/**
 * Entry point for other plugins. Add {@code depend: [Glyphwork]} to your plugin.yml and compile
 * against the {@code glyphwork-api} artifact.
 *
 * <pre>{@code
 * Scene settings = Scene.builder("myplugin:settings", 176, 96)
 *     .title(Component.text("Einstellungen"))
 *     .add(Panel.of(0, 0, 176, 96))
 *     .add(Label.of(8, 7, "Einstellungen"))
 *     .add(Button.of(8, 24, 80, 16)
 *         .text(v -> "Sound: " + (soundOn(v.player()) ? "AN" : "AUS"))
 *         .onClick(click -> { toggleSound(click.player()); click.reopen(); }))
 *     .build();
 * Glyphwork.get().open(player, settings);
 * }</pre>
 */
@org.jetbrains.annotations.ApiStatus.NonExtendable
public interface Glyphwork {

    /** The running Glyphwork instance. */
    static Glyphwork get() {
        Glyphwork g = Bukkit.getServicesManager().load(Glyphwork.class);
        if (g == null) {
            throw new IllegalStateException("Glyphwork is not enabled");
        }
        return g;
    }

    /** Opens the scene as a new screen (clears the back history). */
    void open(Player player, Scene scene);

    /** Closes the Glyphwork screen of this player, if any. */
    void close(Player player);

    /** Whether the player has loaded the Glyphwork resource pack (without it, scenes are unreadable). */
    boolean hasPack(Player player);

    /** Tallest scene the generated pack can show, in pixels; frames below are not drawn. */
    int maxHeight();

    /** The player's display mode (default {@link DisplayMode#FULL}). */
    DisplayMode displayMode(Player player);

    /**
     * Sets the player's display mode; stored with the player. Use this to offer the choice in your
     * own settings (and set {@code players.commands: false} to hide {@code /glyphwork}).
     */
    void displayMode(Player player, DisplayMode mode);

    /** Sends the Glyphwork resource pack to the player (again), e.g. from your own command. */
    void sendPack(Player player);

    /**
     * Draws the player's open Glyphwork screen again, e.g. after another player changed what it
     * shows (a move in a game, a new bid). History, state and pages stay, clicks on the old drawing
     * still count. Nothing happens while the player is in a text prompt, a form or an inventory
     * (the screen is drawn fresh when they come back). Call it on the main thread.
     *
     * @return whether the screen was drawn again
     */
    @org.jetbrains.annotations.ApiStatus.Experimental
    boolean redraw(Player player);

    /**
     * {@link #redraw(Player)} for everyone who has the scene with this id open (shown, not only in
     * their back history), e.g. a lobby board. Call it on the main thread.
     *
     * @return how many screens were drawn again
     */
    @org.jetbrains.annotations.ApiStatus.Experimental
    int redraw(String sceneId);

    /**
     * The scene the player has open, or null: no Glyphwork screen, or it was closed. While the
     * player is in a text prompt or a form of that scene, it still counts as open.
     */
    @org.jetbrains.annotations.ApiStatus.Experimental
    @Nullable Scene openScene(Player player);

    /**
     * Loads the skins of these players (names or UUIDs) for big heads ({@link Head},
     * {@code headSize(16)} and more) ahead of time, so the first drawing already shows their faces
     * instead of the small stand-in head. Completes on the main thread when every lookup has ended,
     * also when a skin was not found; faces that are already there complete at once.
     *
     * <pre>{@code
     * Glyphwork.get().preloadHeads(a.getName(), b.getName())
     *     .completeOnTimeout(null, 3, TimeUnit.SECONDS)   // do not wait long for a slow lookup
     *     .thenRun(() -> Glyphwork.get().open(a, board));
     * }</pre>
     */
    @org.jetbrains.annotations.ApiStatus.Experimental
    java.util.concurrent.CompletableFuture<@Nullable Void> preloadHeads(String... players);

    /**
     * Puts a size of a picture into the pack, for {@link Image#size(int, int)}. 0 for one side keeps
     * the aspect ratio; {@code *} in the name matches any text ({@code "ranks/*"}). Call it in your
     * {@code onEnable}: a new size makes Glyphwork build the pack again one tick later, before
     * players join. Later calls work too, but players then download the pack again.
     */
    @org.jetbrains.annotations.ApiStatus.Experimental
    void imageSize(String image, int width, int height);

    /** Like {@link #imageSize(String, int, int)}, for {@link Image#scale(double)}. */
    @org.jetbrains.annotations.ApiStatus.Experimental
    void imageScale(String image, double scale);

    /**
     * The screen of a YAML menu in {@code plugins/Glyphwork/menus/} by its id (the file name without
     * {@code .yml}), as loaded now, or null if there is none. Open it with {@link Click#open} or
     * {@link #open}; the menu's {@code permission} is not checked here (since 1.6).
     */
    @org.jetbrains.annotations.ApiStatus.Experimental
    @Nullable Scene menu(String id);

    /**
     * Gives the player the menu item of a YAML menu ({@code open-on: item}), like its
     * {@code give-item} action: not if the player carries it already, may not open the menu or the
     * menu has no item (since 1.6).
     *
     * @return whether an item was given
     */
    @org.jetbrains.annotations.ApiStatus.Experimental
    boolean giveMenuItem(Player player, String menuId);

    /**
     * Time left of a wait time: {@link java.time.Duration#ZERO} when {@code key} was never started
     * for the player or {@code length} has passed since. Kept with the player (across restarts),
     * shared with YAML menus: their {@code cooldown-key: daily} is the key {@code "daily"}, an element
     * with only an {@code id} uses {@code "<menu>/<id>"} (since 1.6).
     */
    @org.jetbrains.annotations.ApiStatus.Experimental
    java.time.Duration cooldownLeft(Player player, String key, java.time.Duration length);

    /** Starts the wait time under {@code key} now (see {@link #cooldownLeft}) (since 1.6). */
    @org.jetbrains.annotations.ApiStatus.Experimental
    void startCooldown(Player player, String key);

    /**
     * Entries of an RSS or Atom feed, one map per entry with {@code title}, {@code summary},
     * {@code text}, {@code date}, {@code link}, {@code author}, {@code feed}: loaded in the
     * background and cached like YAML {@code items-from: "rss:..."} ({@code feeds:} in config.yml).
     * While it loads for the first time the list is empty and the view is drawn again shortly
     * after; call it while rendering, e.g. in the items function of a list (since 1.6).
     */
    @org.jetbrains.annotations.ApiStatus.Experimental
    java.util.List<java.util.Map<String, String>> feed(View view, String url);

    /**
     * Entries of a web source of config.yml ({@code web:}), like YAML {@code items-from: "web:..."}:
     * {@code "name"} or {@code "name.path.to.list"}, every element of the array there flattened into
     * a map ({@code "stats.kills"}). Empty for an unknown source or while loading (since 1.6).
     */
    @org.jetbrains.annotations.ApiStatus.Experimental
    java.util.List<java.util.Map<String, String>> web(View view, String source);
}
