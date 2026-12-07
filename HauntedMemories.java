import javax.sound.sampled.*;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.List;
import java.util.function.BiConsumer;

public class HauntedMemories extends JFrame {

    private Entity player;
    private Enemy enemy;
    private int stage = 1;
    private final int MAX_STAGES = 5;
    private int resonance;
    private static final int MAX_RESONANCE = 6;

    private final List<Card> masterPool = new ArrayList<>();
    private final List<Card> deck = new ArrayList<>();
    private final List<Card> drawPile = new ArrayList<>();
    private final List<Card> hand = new ArrayList<>();
    private final List<Card> discardPile = new ArrayList<>();

    private Card selectedTargetCard = null;
    private int sacrificesRemaining = 0;
    private boolean drawingOpeningHand;
    private boolean extraDrawsBlockedThisTurn;
    private boolean blockExtraDrawsNextTurn;
    private boolean inflateForgetCostNextTurn;
    private boolean forceDiscardNextTurn;
    private boolean lockHighestCostNextTurn;
    private Card pendingOblivionCard;
    private int oblivionTurnsRemaining;
    private String bannerText = "Click a memory card to PLAY it.";
    private Color bannerAccent = new Color(168, 85, 247);

    private DreamCanvas canvas;
    private final List<FloatingText> floatingTexts = new ArrayList<>();
    private final List<Particle> particles = new ArrayList<>();
    private final List<String> recentLogs = new ArrayList<>();
    private final Map<Card, Rectangle> cardHitboxes = new LinkedHashMap<>();
    private Rectangle endTurnHitbox = new Rectangle();
    private Rectangle cancelHitbox = new Rectangle();

    private Card hoveredCard = null;
    private boolean hoverEndTurn = false;
    private boolean hoverCancel = false;

    private float animTime = 0f;
    private float shakeIntensity = 0f;
    private float enemyLungeOffset = 0f;
    private float enemyHitFlash = 0f;
    private float playerHitFlash = 0f;

    private final Map<String, Clip> soundClips = new HashMap<>();
    private Clip themeClip;
    private final Map<String, BufferedImage> cardImages = new HashMap<>();
    private final Set<String> invalidCardImages = new HashSet<>();
    private boolean soundUnavailable;

    private final Color BG_TOP = new Color(11, 15, 29);
    private final Color BG_BOTTOM = new Color(24, 18, 43);
    private final Color CARD_SURFACE = new Color(30, 41, 59);
    private final Color ACCENT_PURPLE = new Color(196, 181, 253);
    private final Color ACCENT_CYAN = new Color(103, 232, 249);
    private final Color ACCENT_RED = new Color(251, 113, 133);
    private final Color ACCENT_GOLD = new Color(253, 224, 71);
    private final Color ACCENT_GREEN = new Color(74, 222, 128);

    public HauntedMemories() {
        setTitle("SHATTERED MEMORIES");
        setSize(1200, 840);
        setMinimumSize(new Dimension(1040, 740));
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLocationRelativeTo(null);

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                for (Clip clip : soundClips.values()) {
                    clip.stop();
                    clip.close();
                }
                stopTheme();
            }
        });

        initCardPool();
        canvas = new DreamCanvas();
        setContentPane(canvas);
        startNewRun();

        javax.swing.Timer loop = new javax.swing.Timer(16, e -> updateAnimations());
        loop.start();
        startTheme();
    }

    private void initCardPool() {
        masterPool.clear();

        masterPool.add(new Card("Childhood Toy", "🧸", 0,
                "Gain 4 Clarity (Shield)", "FORGET: Heal 5 Sanity",
                (p, e) -> p.addShield(4),
                (p, e) -> { p.heal(5); log("Warm nostalgia heals 5 Sanity!"); }));

        masterPool.add(new Card("Fading Photograph", "🖼️", 0,
                "Deal 4 Dmg", "FORGET: Draw 1 Memory",
                (p, e) -> e.takeDamage(4),
                (p, e) -> { drawCards(1); log("A flash of insight draws 1 card!"); }));

        masterPool.add(new Card("Lullaby Echo", "🎵", 0,
                "Deal 3 Dmg & Gain 2 Clarity", "FORGET: Gain 6 Clarity",
                (p, e) -> { e.takeDamage(3); p.addShield(2); },
                (p, e) -> { p.addShield(6); log("Soothing melody grants 6 Clarity!"); }));

        masterPool.add(new Card("Bitter Regret", "🥀", 0,
                "Deal 5 Dmg", "FORGET: Deal 5 Dmg to Nightmare",
                (p, e) -> e.takeDamage(5),
                (p, e) -> { e.takeDamage(5); log("Weaponized regret strikes for 5 Dmg!"); }));

        masterPool.add(new Card("Lucid Strike", "🗡️", 1,
                "Deal 12 Dmg", "FORGET: Deal 4 Dmg & Gain 3 Clarity",
                (p, e) -> e.takeDamage(12),
                (p, e) -> { e.takeDamage(4); p.addShield(3); log("Shattered blade deals 4 Dmg & +3 Clarity!"); }));

        masterPool.add(new Card("Sanctuary Wall", "🕯️", 1,
                "Gain 12 Clarity (Shield)", "FORGET: Heal 4 Sanity",
                (p, e) -> p.addShield(12),
                (p, e) -> { p.heal(4); log("Candlelight restores 4 Sanity!"); }));

        masterPool.add(new Card("Soul Siphon", "👁️", 1,
                "Deal 8 Dmg & Heal 4 Sanity", "FORGET: Draw 1 Memory",
                (p, e) -> { e.takeDamage(8); p.heal(4); },
                (p, e) -> { drawCards(1); log("The eye opens: Draw 1 card!"); }));

        masterPool.add(new Card("Cursed Keepsake", "🗝️", 1,
                "Deal 15 Dmg (Lose 2 Sanity)", "FORGET: Deal 7 Dmg",
                (p, e) -> { e.takeDamage(15); p.loseDirectHp(2); },
                (p, e) -> { e.takeDamage(7); log("Broken key lashes out for 7 Dmg!"); }));

        masterPool.add(new Card("Epiphany Nova", "🌌", 2,
                "Deal 24 Dmg", "FORGET: Gain 8 Clarity & Draw 1",
                (p, e) -> e.takeDamage(24),
                (p, e) -> { p.addShield(8); drawCards(1); log("Cosmic burst: +8 Clarity & Draw 1!"); }));

        masterPool.add(new Card("Total Repression", "🔒", 2,
                "Gain 20 Clarity & Heal 6 Sanity", "FORGET: Deal 9 Dmg",
                (p, e) -> { p.addShield(20); p.heal(6); },
                (p, e) -> { e.takeDamage(9); log("Locked trauma explodes for 9 Dmg!"); }));

        masterPool.add(new Card("Glass Compass", "🧭", 0,
                "Deal 2 Dmg; gain 3 Clarity if shielded", "FORGET: Gain 4 Clarity",
                (p, e) -> { e.takeDamage(2); if (p.shield > 0) p.addShield(3); },
                (p, e) -> p.addShield(4)));

        masterPool.add(new Card("Static Photograph", "📻", 0,
                "Deal 2 Dmg and draw 1", "FORGET: Deal 3 Dmg",
                (p, e) -> { e.takeDamage(2); drawCards(1); },
                (p, e) -> e.takeDamage(3)));

        masterPool.add(new Card("Paper Crown", "👑", 0,
                "Gain 3 Clarity and heal 1", "FORGET: Gain 4 Clarity",
                (p, e) -> { p.addShield(3); p.heal(1); },
                (p, e) -> p.addShield(4)));

        masterPool.add(new Card("Afterimage", "🌫️", 0,
                "Deal 3 Dmg; gain 2 Clarity if shielded", "FORGET: Draw 1",
                (p, e) -> { e.takeDamage(3); if (p.shield > 0) p.addShield(2); },
                (p, e) -> drawCards(1)));

        masterPool.add(new Card("Unsent Letter", "✉️", 1,
                "Deal 8 Dmg and draw 1", "FORGET: Heal 3 Sanity",
                (p, e) -> { e.takeDamage(8); drawCards(1); },
                (p, e) -> p.heal(3)));

        masterPool.add(new Card("Dreamcatcher", "🕸️", 1,
                "Gain 7 Clarity; +5 if enemy will attack", "FORGET: Deal 5 Dmg",
                (p, e) -> { p.addShield(7); if (enemy.intentIsAttack) p.addShield(5); },
                (p, e) -> e.takeDamage(5)));

        masterPool.add(new Card("Mirror Step", "🪞", 1,
                "Deal 4 Dmg; +5 Clarity if enemy shielded", "FORGET: Gain 5 Clarity",
                (p, e) -> { boolean hadShield = e.shield > 0; e.takeDamage(4); if (hadShield) p.addShield(5); },
                (p, e) -> p.addShield(5)));

        masterPool.add(new Card("Echo Chamber", "📣", 1,
                "Deal 5 Dmg +1 per forgotten card (max +8)", "FORGET: Deal 4 Dmg",
                (p, e) -> e.takeDamage(5 + Math.min(8, Math.max(0, discardPile.size() - 1))),
                (p, e) -> e.takeDamage(4)));

        masterPool.add(new Card("Borrowed Time", "⌛", 1,
                "Deal 16 Dmg and lose 4 Sanity", "FORGET: Heal 2 and gain 3 Clarity",
                (p, e) -> { e.takeDamage(16); p.loseDirectHp(4); },
                (p, e) -> { p.heal(2); p.addShield(3); }));

        masterPool.add(new Card("Memory Palace", "🏛️", 2,
                "Draw 2 and gain 6 Clarity", "FORGET: Heal 4 Sanity",
                (p, e) -> { drawCards(2); p.addShield(6); },
                (p, e) -> p.heal(4)));

        masterPool.add(new Card("Fractured Hourglass", "⏳", 2,
                "Deal 8 Dmg +3 per other card in hand", "FORGET: Deal 6 Dmg",
                (p, e) -> e.takeDamage(8 + hand.size() * 3),
                (p, e) -> e.takeDamage(6)));

        masterPool.add(new Card("Lighthouse Ward", "🗼", 2,
                "Gain 12 Clarity and heal 5 Sanity", "FORGET: Gain 7 Clarity",
                (p, e) -> { p.addShield(12); p.heal(5); },
                (p, e) -> p.addShield(7)));

        masterPool.add(new Card("Severed Thread", "🧵", 1,
                "Deal 9 Dmg", "FORGET: Deal 3 Dmg and draw 1",
                (p, e) -> e.takeDamage(9),
                (p, e) -> { e.takeDamage(3); drawCards(1); }));

        masterPool.add(new Card("Quiet Room", "🚪", 1,
                "Heal 2 Sanity and gain 5 Clarity", "FORGET: Deal 4 Dmg",
                (p, e) -> { p.heal(2); p.addShield(5); },
                (p, e) -> e.takeDamage(4)));

        masterPool.add(new Card("Waking Ember", "🔥", 0,
                "Deal 2 Dmg and gain 1 Resonance", "FORGET: Gain 2 Clarity",
                (p, e) -> { e.takeDamage(2); gainResonance(1); },
                (p, e) -> p.addShield(2)));
        masterPool.add(new Card("Paper Boat", "⛵", 0,
                "Gain 3 Clarity", "FORGET: Draw 1 Memory",
                (p, e) -> p.addShield(3),
                (p, e) -> drawCards(1)));
        masterPool.add(new Card("Blue Hour", "🌙", 0,
                "Draw 1 Memory", "FORGET: Heal 2 Sanity",
                (p, e) -> drawCards(1),
                (p, e) -> p.heal(2)));
        masterPool.add(new Card("Doorway Chalk", "🖍️", 0,
                "Deal 4 Dmg", "FORGET: Gain 3 Clarity",
                (p, e) -> e.takeDamage(4),
                (p, e) -> p.addShield(3)));
        masterPool.add(new Card("Static Bloom", "💠", 0,
                "Deal 2 Dmg and gain 2 Clarity", "FORGET: Deal 3 Dmg",
                (p, e) -> { e.takeDamage(2); p.addShield(2); },
                (p, e) -> e.takeDamage(3)));
        masterPool.add(new Card("Soft Landing", "🪶", 0,
                "Heal 2 Sanity", "FORGET: Gain 1 additional Resonance",
                (p, e) -> p.heal(2),
                (p, e) -> gainResonance(1)));
        masterPool.add(new Card("Lantern Keeper", "🏮", 1,
                "Gain 7 Clarity; spend up to 2 Res for +3 each", "FORGET: Heal 2 Sanity",
                (p, e) -> p.addShield(7 + spendResonance(2) * 3),
                (p, e) -> p.heal(2)));
        masterPool.add(new Card("Needle and Thread", "🪡", 1,
                "Deal 7 Dmg; spend 1 Res for +5 Dmg", "FORGET: Deal 4 Dmg",
                (p, e) -> e.takeDamage(7 + spendResonance(1) * 5),
                (p, e) -> e.takeDamage(4)));
        masterPool.add(new Card("Moonlit Index", "📚", 1,
                "Draw 2 Memories and gain 3 Clarity", "FORGET: Gain 2 Clarity",
                (p, e) -> { drawCards(2); p.addShield(3); },
                (p, e) -> p.addShield(2)));
        masterPool.add(new Card("Velvet Rope", "🎭", 1,
                "Deal 8 Dmg; +5 if you have Clarity", "FORGET: Draw 1 Memory",
                (p, e) -> e.takeDamage(8 + (p.shield > 0 ? 5 : 0)),
                (p, e) -> drawCards(1)));
        masterPool.add(new Card("Undertow", "🌊", 1,
                "Deal 8 Dmg; spend up to 3 Res to heal 2 each", "FORGET: Gain 4 Clarity",
                (p, e) -> { e.takeDamage(8); p.heal(spendResonance(3) * 2); },
                (p, e) -> p.addShield(4)));
        masterPool.add(new Card("False Awakening", "☀️", 1,
                "Heal 3 Sanity & draw 1; spend 1 Res to draw 1", "FORGET: Deal 4 Dmg",
                (p, e) -> { p.heal(3); drawCards(1 + spendResonance(1)); },
                (p, e) -> e.takeDamage(4)));
        masterPool.add(new Card("Red Thread", "🧶", 1,
                "Deal 6 Dmg and gain 1 Resonance", "FORGET: Gain 4 Clarity",
                (p, e) -> { e.takeDamage(6); gainResonance(1); },
                (p, e) -> p.addShield(4)));
        masterPool.add(new Card("Unlit Match", "🕯️", 1,
                "Deal 11 Dmg; +4 if enemy intends to shield", "FORGET: Gain 3 Clarity",
                (p, e) -> e.takeDamage(11 + (!enemy.intentIsAttack ? 4 : 0)),
                (p, e) -> p.addShield(3)));
        masterPool.add(new Card("Familiar Footsteps", "👣", 1,
                "Gain 5 Clarity; +4 if holding 3+ cards", "FORGET: Heal 2 Sanity",
                (p, e) -> p.addShield(5 + (hand.size() >= 3 ? 4 : 0)),
                (p, e) -> p.heal(2)));
        masterPool.add(new Card("Last Postcard", "💌", 1,
                "Deal 9 Dmg & heal 2 per 2 Resonance held", "FORGET: Draw 1 Memory",
                (p, e) -> { e.takeDamage(9); p.heal((resonance / 2) * 2); },
                (p, e) -> drawCards(1)));
        masterPool.add(new Card("Dead Reckoning", "🧿", 2,
                "Deal 14 Dmg; spend up to 3 Res for +3 each", "FORGET: Deal 5 Dmg",
                (p, e) -> e.takeDamage(14 + spendResonance(3) * 3),
                (p, e) -> e.takeDamage(5)));
        masterPool.add(new Card("Borrowed Dream", "🛌", 2,
                "Draw 3 Memories; spend 2 Res to heal 5", "FORGET: Gain 5 Clarity",
                (p, e) -> { drawCards(3); if (resonance >= 2 && spendResonance(2) == 2) p.heal(5); },
                (p, e) -> p.addShield(5)));
        masterPool.add(new Card("Great Silence", "🤫", 2,
                "Deal 18 Dmg; spend 2 Res or lose 4 Sanity", "FORGET: Deal 6 Dmg",
                (p, e) -> { e.takeDamage(18); if (resonance < 2 || spendResonance(2) < 2) p.loseDirectHp(4); },
                (p, e) -> e.takeDamage(6)));
        masterPool.add(new Card("Choir of Ashes", "🎼", 2,
                "Deal 11 Dmg & gain 8 Clarity (+5 if shielded)", "FORGET: Heal 3 Sanity",
                (p, e) -> { boolean hadShield = e.shield > 0; e.takeDamage(11); p.addShield(8 + (hadShield ? 5 : 0)); },
                (p, e) -> p.heal(3)));
        masterPool.add(new Card("Heartbeat Meter", "💓", 0,
                "Deal 3 Dmg; +4 Clarity if 3+ Resonance", "FORGET: Gain 1 Resonance",
                (p, e) -> { e.takeDamage(3); if (resonance >= 3) p.addShield(4); },
                (p, e) -> gainResonance(1)));
        masterPool.add(new Card("Candle Eater", "🕯️", 0,
                "Gain 3 Clarity; spend up to 2 Res to draw 1 each", "FORGET: Gain 2 Clarity",
                (p, e) -> { p.addShield(3); drawCards(spendResonance(2)); },
                (p, e) -> p.addShield(2)));
        masterPool.add(new Card("Tuning Fork", "🔔", 1,
                "Deal 7 Dmg; spend up to 3 Res for +2 each", "FORGET: Heal 2 Sanity",
                (p, e) -> e.takeDamage(7 + spendResonance(3) * 2),
                (p, e) -> p.heal(2)));
        masterPool.add(new Card("Glass Choir", "🔮", 1,
                "Gain 6 Clarity; heal 3 if 4+ Resonance", "FORGET: Gain 3 Clarity",
                (p, e) -> { p.addShield(6); if (resonance >= 4) p.heal(3); },
                (p, e) -> p.addShield(3)));
        masterPool.add(new Card("Blackout Waltz", "🖤", 2,
                "Deal 16 Dmg; spend ALL Res for +2 each", "FORGET: Deal 5 Dmg & +1 Res",
                (p, e) -> e.takeDamage(16 + spendResonance(MAX_RESONANCE) * 2),
                (p, e) -> { e.takeDamage(5); gainResonance(1); }));
        masterPool.add(new Card("Tidal Memory", "🌊", 2,
                "Deal 10 Dmg; spend up to 3 Res (+3 Dmg & +4 Clarity)", "FORGET: Gain 5 Clarity",
                (p, e) -> { int s = spendResonance(3); e.takeDamage(10 + s * 3); p.addShield(s * 4); },
                (p, e) -> p.addShield(5)));
    }
    private Card copyCard(Card c) {
        return new Card(c.name, c.icon, c.cost, c.playDesc, c.discardDesc,
                c.playAction, c.discardAction, c.imagePath, c.instanceId);
    }
    private Card copyCardForDeck(Card c) {
        return new Card(c.name, c.icon, c.cost, c.playDesc, c.discardDesc,
                c.playAction, c.discardAction, c.imagePath);
    }
    private void startNewRun() {
        player = new Entity("Dreamer", 50, true);
        stage = 1;
        resetEnemyEffects();
        deck.clear();
        addRandomStarterCards(0, 4);
        addRandomStarterCards(1, 3);
        addRandomStarterCards(2, 1);
        Collections.shuffle(deck);
        recentLogs.clear();
        floatingTexts.clear();
        particles.clear();
        log("You fall into a deep nightmare...");
        log("Forgetting cards grants +1 Resonance (Max 6).");
        log("At 6/6 Resonance, end-turn Overload deals damage equal to half your current Sanity.");
        startStage(stage);
    }
    private void addRandomStarterCards(int cost, int count) {
        List<Card> eligible = new ArrayList<>();
        for (Card card : masterPool) {
            if (card.cost == cost) eligible.add(card);
        }
        Collections.shuffle(eligible);
        for (int i = 0; i < count && i < eligible.size(); i++) {
            deck.add(copyCardForDeck(eligible.get(i)));
        }
    }
    private void startStage(int stageNum) {
        enemy = createEnemyForStage(stageNum);
        player.shield = 0;
        resonance = 0;
        resetEnemyEffects();
        selectedTargetCard = null;
        sacrificesRemaining = 0;
        drawPile.clear();
        hand.clear();
        discardPile.clear();
        for (Card c : deck) drawPile.add(copyCard(c));
        Collections.shuffle(drawPile);
        log("DEPTH " + stageNum + ": " + enemy.name + " manifests!");
        enemy.rollNextIntent();
        if (enemy.intentIsSpecial) log(enemy.name + " prepares " + enemy.specialTelegraph() + ".");
        startPlayerTurn();
    }
    private void resetEnemyEffects() {
        drawingOpeningHand = false;
        extraDrawsBlockedThisTurn = false;
        blockExtraDrawsNextTurn = false;
        inflateForgetCostNextTurn = false;
        forceDiscardNextTurn = false;
        lockHighestCostNextTurn = false;
        pendingOblivionCard = null;
        oblivionTurnsRemaining = 0;
    }
    private Enemy createEnemyForStage(int s) {
        switch (s) {
            case 1: return new Enemy("Creeping Doubt", 32, 6, 5, 1);
            case 2: return new Enemy("Hollow Reflection", 46, 8, 7, 2);
            case 3: return new Enemy("Regret Weaver", 62, 11, 8, 3);
            case 4: return new Enemy("The Sleep Paralysis", 78, 13, 10, 4);
            default: return new Enemy("LORD OF THE VOID", 105, 13, 12, 5);
        }
    }
    private void startPlayerTurn() {
        player.shield = 0;
        selectedTargetCard = null;
        sacrificesRemaining = 0;
        for (Card card : hand) {
            card.forgetCostPenalty = 0;
            card.lockedThisTurn = false;
        }
        extraDrawsBlockedThisTurn = blockExtraDrawsNextTurn;
        blockExtraDrawsNextTurn = false;
        drawingOpeningHand = true;
        drawCards(5);
        drawingOpeningHand = false;
        if (inflateForgetCostNextTurn && !hand.isEmpty()) {
            Card affected = hand.get(new Random().nextInt(hand.size()));
            affected.forgetCostPenalty = 1;
            log("Whisper of Hesitation raises " + affected.name + "'s Forget cost this turn.");
        }
        inflateForgetCostNextTurn = false;
        if (forceDiscardNextTurn && !hand.isEmpty()) {
            Card discarded = hand.remove(new Random().nextInt(hand.size()));
            discardPile.add(discarded);
            log("Shattered Gaze forces you to discard " + discarded.name + " (no Forget effect).");
        }
        forceDiscardNextTurn = false;
        if (lockHighestCostNextTurn && !hand.isEmpty()) {
            Card locked = Collections.max(hand,
                    Comparator.comparingInt(c -> c.cost + c.forgetCostPenalty));
            locked.lockedThisTurn = true;
            log("Tangled Threads locks " + locked.name + " from being played this turn.");
        }
        lockHighestCostNextTurn = false;
        updateBanner();
    }
    private void drawCards(int count) {
        if (count <= 0 || (extraDrawsBlockedThisTurn && !drawingOpeningHand)) return;
        for (int i = 0; i < count; i++) {
            if (drawPile.isEmpty()) {
                if (discardPile.isEmpty()) break;
                drawPile.addAll(discardPile);
                discardPile.clear();
                Collections.shuffle(drawPile);
                log("Reshuffled forgotten memories.");
            }
            if (hand.size() < 7) {
                Card drawn = drawPile.remove(0);
                drawn.forgetCostPenalty = 0;
                drawn.lockedThisTurn = false;
                hand.add(drawn);
            }
        }
    }
    private void gainResonance(int amount) {
        int gained = Math.min(amount, MAX_RESONANCE - resonance);
        if (gained > 0) {
            resonance += gained;
            spawnFloatingText("+" + gained + " Resonance", canvas.getWidth() * 0.5f, canvas.getHeight() * 0.52f, ACCENT_GOLD);
            spawnBurst(canvas.getWidth() * 0.5f, canvas.getHeight() * 0.52f, ACCENT_GOLD, 12);
        }
    }
    private int spendResonance(int amount) {
        int spent = Math.min(amount, resonance);
        resonance -= spent;
        if (spent > 0) {
            log("Spent " + spent + " Resonance.");
            spawnFloatingText("-" + spent + " Resonance", canvas.getWidth() * 0.5f, canvas.getHeight() * 0.52f, ACCENT_PURPLE);
        }
        return spent;
    }
    private void handleCardClick(Card clicked) {
        if (!hand.contains(clicked)) return;
        if (selectedTargetCard == null) {
            if (clicked.lockedThisTurn) {
                bannerText = clicked.name + " is locked and cannot be played this turn.";
                bannerAccent = ACCENT_RED;
                playSound("error");
                return;
            }
            if (clicked.cost + clicked.forgetCostPenalty == 0) {
                executePlayCard(clicked);
            } else {
                int forgetCost = clicked.cost + clicked.forgetCostPenalty;
                if (hand.size() - 1 < forgetCost) {
                    bannerText = "Not enough other memories in hand to forget!";
                    bannerAccent = ACCENT_RED;
                    shakeIntensity = 6f;
                    playSound("error");
                    return;
                }
                selectedTargetCard = clicked;
                sacrificesRemaining = forgetCost;
                playSound("select");
                updateBanner();
            }
            return;
        }
        if (clicked == selectedTargetCard) {
            cancelSelection();
            return;
        }
        Rectangle box = cardHitboxes.get(clicked);
        if (box != null) {
            spawnBurst((float) box.getCenterX(), (float) box.getCenterY(), ACCENT_RED, 22);
            spawnFloatingText("FORGOTTEN", (float) box.getCenterX(), (float) box.getCenterY(), ACCENT_RED);
        }
        playSound("forget");
        hand.remove(clicked);
        discardPile.add(clicked);
        log("Forgot [" + clicked.name + "] -> " + forgetEffect(clicked));
        gainResonance(1);
        clicked.onDiscard(player, enemy);
        sacrificesRemaining--;
        if (player.hp <= 0) {
            selectedTargetCard = null;
            checkBattleOutcome();
            return;
        }
        if (enemy.hp <= 0) {
            selectedTargetCard = null;
            checkBattleOutcome();
            return;
        }
        if (sacrificesRemaining <= 0) {
            Card toPlay = selectedTargetCard;
            selectedTargetCard = null;
            executePlayCard(toPlay);
        } else {
            updateBanner();
        }
    }
    private void executePlayCard(Card card) {
        Rectangle box = cardHitboxes.get(card);
        if (box != null) {
            spawnBurst((float) box.getCenterX(), (float) box.getCenterY(), ACCENT_CYAN, 20);
        }
        playSound("play");
        hand.remove(card);
        discardPile.add(card);
        log("Played [" + card.name + "]: " + card.playDesc);
        card.play(player, enemy);
        updateBanner();
        checkBattleOutcome();
    }
    private void cancelSelection() {
        selectedTargetCard = null;
        sacrificesRemaining = 0;
        hoveredCard = null;
        updateBanner();
    }
    private void endPlayerTurn() {
        if (selectedTargetCard != null) cancelSelection();
        tickOblivionCountdown();
        Card oblivionTarget = enemy.intentIsSpecial && enemy.bossType == 5 && enemy.specialIndex == 1
                && pendingOblivionCard == null && !hand.isEmpty() ? hand.get(0) : null;
        discardPile.addAll(hand);
        hand.clear();
        if (resonance >= MAX_RESONANCE) {
            int overloadDamage = (player.hp + 1) / 2;
            log("RESONANCE OVERLOAD! Lost " + overloadDamage + " Sanity & 2 Resonance!");
            spawnFloatingText("OVERLOAD -" + overloadDamage + "!", canvas.getWidth() * 0.5f, canvas.getHeight() * 0.45f, ACCENT_RED);
            player.takeUnshieldableDamage(overloadDamage);
            resonance -= 2;
            if (player.hp <= 0) {
                checkBattleOutcome();
                return;
            }
        }
        enemy.shield = 0;
        if (enemy.intentIsSpecial) {
            resolveEnemySpecial(oblivionTarget);
        } else if (enemy.intentIsAttack) {
            playSound("hit");
            enemyLungeOffset = 38f;
            log(enemy.name + " strikes for " + enemy.intentValue + " damage!");
            player.takeDamage(enemy.intentValue);
        } else {
            playSound("shield");
            log(enemy.name + " gathers " + enemy.intentValue + " Clarity!");
            enemy.addShield(enemy.intentValue);
        }
        extraDrawsBlockedThisTurn = false;
        if (!checkBattleOutcome()) {
            enemy.rollNextIntent();
            if (enemy.intentIsSpecial) log(enemy.name + " prepares " + enemy.specialTelegraph() + ".");
            startPlayerTurn();
        }
    }
    private void tickOblivionCountdown() {
        if (pendingOblivionCard == null) return;
        oblivionTurnsRemaining--;
        log("Oblivion Gaze: " + oblivionTurnsRemaining + " turn(s) to defeat the Lord of the Void.");
        if (oblivionTurnsRemaining <= 0) {
            String doomedId = pendingOblivionCard.instanceId;
            deck.removeIf(card -> card.instanceId.equals(doomedId));
            log(pendingOblivionCard.name + " is lost from your deck to Oblivion.");
            pendingOblivionCard = null;
        }
    }
    private void resolveEnemySpecial(Card oblivionTarget) {
        enemyLungeOffset = 30f;
        switch (enemy.bossType) {
            case 1:
                if (enemy.specialIndex == 0) {
                    inflateForgetCostNextTurn = true;
                    log("Creeping Doubt whispers: one random card costs +1 to Forget next turn.");
                } else {
                    Card doubt = new Card("Doubt", "❔", 0,
                            "No effect", "Take 2 Sanity damage",
                            (p, e) -> { },
                            (p, e) -> p.takeUnshieldableDamage(2));
                    discardPile.add(doubt);
                    log("Lingering Shadow adds a Doubt curse to your Forgotten pile.");
                }
                break;
            case 2:
                if (enemy.specialIndex == 0) {
                    int copiedShield = player.shield;
                    enemy.addShield(copiedShield);
                    log("Mirror Mimicry copies your " + copiedShield + " Clarity.");
                } else {
                    playSound("hit");
                    player.takeDamage(6);
                    forceDiscardNextTurn = true;
                    log("Shattered Gaze hits for 6 and will discard one random card next turn.");
                }
                break;
            case 3:
                if (enemy.specialIndex == 0) {
                    int forgottenCount = discardPile.size();
                    int damage = forgottenCount * 2;
                    player.takeDamage(damage);
                    int returned = Math.min(2, discardPile.size());
                    for (int i = 0; i < returned; i++) {
                        int index = new Random().nextInt(discardPile.size());
                        drawPile.add(discardPile.remove(index));
                    }
                    Collections.shuffle(drawPile);
                    log("Dredge the Past returns " + returned + " memories and deals "
                            + damage + " damage (" + forgottenCount + " forgotten).");
                } else {
                    lockHighestCostNextTurn = true;
                    log("Tangled Threads will lock your highest-cost card next turn.");
                }
                break;
            case 4:
                if (enemy.specialIndex == 0) {
                    blockExtraDrawsNextTurn = true;
                    log("Crushing Weight prevents extra card draws next turn.");
                } else {
                    playSound("hit");
                    if (resonance >= 3) {
                        player.takeDamage(12);
                        log("Suffocating Dread deals 12 damage; your Resonance lets Clarity absorb it.");
                    } else {
                        player.takeUnshieldableDamage(12);
                        log("Suffocating Dread deals 12 unshieldable damage (need 3 Resonance to resist).");
                    }
                }
                break;
            default:
                if (enemy.specialIndex == 0) {
                    int stolen = Math.min(3, resonance);
                    resonance -= stolen;
                    enemy.maxHp += stolen * 5;
                    enemy.heal(stolen * 5);
                    enemy.baseAtk += stolen * 3;
                    log("Resonance Siphon steals " + stolen + " Resonance, gains "
                            + (stolen * 5) + " max/current HP, and raises attack by " + (stolen * 3) + ".");
                } else if (oblivionTarget != null) {
                    pendingOblivionCard = oblivionTarget;
                    oblivionTurnsRemaining = 3;
                    discardPile.removeIf(card -> card.instanceId.equals(oblivionTarget.instanceId));
                    log("Oblivion Gaze exiles " + oblivionTarget.name
                            + "! Defeat the Lord within 3 turns to save it.");
                } else {
                    log("Oblivion Gaze finds no card to exile.");
                }
                break;
        }
    }
    private boolean checkBattleOutcome() {
        if (player.hp <= 0) {
            playSound("gameover");
            int choice = JOptionPane.showConfirmDialog(this,
                    "Your sanity shattered on Depth " + stage + ".\nDream again?",
                    "Nightmare Consumed You", JOptionPane.YES_NO_OPTION);
            if (choice == JOptionPane.YES_OPTION) startNewRun();
            else System.exit(0);
            return true;
        }
        if (enemy.hp <= 0) {
            playSound("victory");
            if (stage >= MAX_STAGES) {
                int choice = JOptionPane.showConfirmDialog(this,
                        "You conquered the Lord of the Void and woke up!\nPlay another run?",
                        "AWAKENED!", JOptionPane.YES_NO_OPTION);
                if (choice == JOptionPane.YES_OPTION) startNewRun();
                else System.exit(0);
                return true;
            }
            offerCardReward();
            stage++;
            startStage(stage);
            return true;
        }
        return false;
    }
    private void offerCardReward() {
        Collections.shuffle(masterPool);
        Card[] choices = { masterPool.get(0), masterPool.get(1), masterPool.get(2) };
        int[] pick = { -1 };
        JDialog dialog = new JDialog(this, "Depth " + stage + " Cleared!", true);
        JPanel rewardPanel = new JPanel();
        rewardPanel.setLayout(new BoxLayout(rewardPanel, BoxLayout.Y_AXIS));
        rewardPanel.setBorder(new EmptyBorder(16, 18, 16, 18));
        rewardPanel.setBackground(BG_TOP);
        JLabel heading = new JLabel("Choose one memory to anchor in your mind:");
        heading.setForeground(Color.WHITE);
        heading.setFont(new Font("SansSerif", Font.BOLD, 16));
        heading.setAlignmentX(Component.LEFT_ALIGNMENT);
        rewardPanel.add(heading);
        rewardPanel.add(Box.createVerticalStrut(12));
        Dimension btnSize = new Dimension(490, 88);
        for (int i = 0; i < choices.length; i++) {
            final int idx = i;
            Card card = choices[i];
            String html = "<html><b>" + card.icon + " " + card.name
                    + " | Forget Cost: " + card.cost + "</b><br>"
                    + "PLAY: " + card.playDesc + "<br>"
                    + "FORGET: " + forgetEffect(card) + "</html>";
            JButton btn = new JButton(html);
            btn.setPreferredSize(btnSize);
            btn.setMaximumSize(btnSize);
            btn.setHorizontalAlignment(SwingConstants.LEFT);
            btn.setBackground(CARD_SURFACE);
            btn.setForeground(Color.WHITE);
            btn.setFocusPainted(false);
            btn.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(ACCENT_PURPLE, 1),
                    new EmptyBorder(8, 12, 8, 12)));
            btn.setAlignmentX(Component.LEFT_ALIGNMENT);
            btn.addActionListener(e -> {
                pick[0] = idx;
                dialog.dispose();
            });
            rewardPanel.add(btn);
            rewardPanel.add(Box.createVerticalStrut(8));
        }
        JButton skipBtn = new JButton("Skip Reward — Heal 10 Sanity");
        skipBtn.setBackground(new Color(51, 65, 85));
        skipBtn.setForeground(Color.WHITE);
        skipBtn.setFocusPainted(false);
        skipBtn.setAlignmentX(Component.LEFT_ALIGNMENT);
        skipBtn.addActionListener(e -> dialog.dispose());
        rewardPanel.add(skipBtn);
        dialog.setContentPane(rewardPanel);
        dialog.setResizable(false);
        dialog.pack();
        dialog.setLocationRelativeTo(this);
        dialog.setVisible(true);
        if (pick[0] >= 0) {
            Card chosen = choices[pick[0]];
            deck.add(copyCardForDeck(chosen));
            log("Anchored [" + chosen.name + "] into your deck.");
        } else {
            player.heal(10);
            log("Rested peacefully (+10 Sanity).");
        }
    }
    private void updateBanner() {
        if (selectedTargetCard == null) {
            bannerText = "Click a memory card to PLAY it.";
            bannerAccent = new Color(139, 92, 246);
        } else {
            bannerText = "FUELING [" + selectedTargetCard.name.toUpperCase() + "]: Click "
                    + sacrificesRemaining + " memory card(s) to FORGET!";
            bannerAccent = ACCENT_RED;
        }
    }
    private void log(String msg) {
        recentLogs.add(msg);
        if (recentLogs.size() > 7) recentLogs.remove(0);
    }
    private String forgetEffect(Card card) {
        return card.discardDesc.replaceFirst("(?i)^\\s*FORGET:\\s*", "");
    }
    private void updateAnimations() {
        animTime += 0.04f;
        if (shakeIntensity > 0) shakeIntensity = Math.max(0, shakeIntensity - 0.8f);
        if (enemyLungeOffset > 0) enemyLungeOffset = Math.max(0, enemyLungeOffset - 2.5f);
        if (enemyHitFlash > 0) enemyHitFlash = Math.max(0, enemyHitFlash - 0.08f);
        if (playerHitFlash > 0) playerHitFlash = Math.max(0, playerHitFlash - 0.08f);
        if (particles.size() < 35 && Math.random() < 0.35) {
            particles.add(new Particle(
                    (float) (Math.random() * Math.max(800, canvas.getWidth())),
                    canvas.getHeight() + 10,
                    (float) ((Math.random() - 0.5) * 0.6),
                    (float) (-0.5 - Math.random() * 1.1),
                    new Color(168, 130, 255, 90),
                    180
            ));
        }
        Iterator<Particle> pit = particles.iterator();
        while (pit.hasNext()) {
            Particle p = pit.next();
            p.x += p.vx;
            p.y += p.vy;
            p.life--;
            if (p.life <= 0) pit.remove();
        }
        Iterator<FloatingText> fit = floatingTexts.iterator();
        while (fit.hasNext()) {
            FloatingText ft = fit.next();
            ft.y -= 1.1f;
            ft.life--;
            if (ft.life <= 0) fit.remove();
        }
        canvas.repaint();
    }
    private void spawnFloatingText(String text, float x, float y, Color color) {
        floatingTexts.add(new FloatingText(text, x, y, color, 65));
    }
    private void spawnBurst(float x, float y, Color color, int count) {
        for (int i = 0; i < count; i++) {
            double angle = Math.random() * Math.PI * 2;
            double speed = 1.5 + Math.random() * 4.5;
            particles.add(new Particle(
                    x, y,
                    (float) (Math.cos(angle) * speed),
                    (float) (Math.sin(angle) * speed),
                    color,
                    35 + (int) (Math.random() * 20)
            ));
        }
    }
    private class DreamCanvas extends JPanel {
        DreamCanvas() {
            setDoubleBuffered(true);
            addMouseMotionListener(new MouseMotionAdapter() {
                @Override
                public void mouseMoved(MouseEvent e) {
                    Point pt = e.getPoint();
                    Card prevHover = hoveredCard;
                    hoveredCard = null;
                    List<Card> keys = new ArrayList<>(cardHitboxes.keySet());
                    for (int i = keys.size() - 1; i >= 0; i--) {
                        Card c = keys.get(i);
                        if (cardHitboxes.get(c).contains(pt)) {
                            hoveredCard = c;
                            break;
                        }
                    }
                    if (hoveredCard != null && hoveredCard != prevHover) {
                        playSound("hover");
                    }
                    hoverEndTurn = endTurnHitbox.contains(pt);
                    hoverCancel = (selectedTargetCard != null) && cancelHitbox.contains(pt);
                    setCursor((hoveredCard != null || hoverEndTurn || hoverCancel)
                            ? Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
                            : Cursor.getDefaultCursor());
                }
            });
            addMouseListener(new MouseAdapter() {
                @Override
                public void mousePressed(MouseEvent e) {
                    if (hoveredCard != null) {
                        handleCardClick(hoveredCard);
                    } else if (hoverCancel && selectedTargetCard != null) {
                        cancelSelection();
                    } else if (hoverEndTurn) {
                        endPlayerTurn();
                    }
                }
            });
        }
        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            int w = getWidth();
            int h = getHeight();
            if (shakeIntensity > 0) {
                int sx = (int) ((Math.random() - 0.5) * shakeIntensity * 2);
                int sy = (int) ((Math.random() - 0.5) * shakeIntensity * 2);
                g2.translate(sx, sy);
            }
            GradientPaint bgGrad = new GradientPaint(0, 0, BG_TOP, 0, h, BG_BOTTOM);
            g2.setPaint(bgGrad);
            g2.fillRect(0, 0, w, h);
            float pulse = (float) (Math.sin(animTime * 1.5) * 18);
            RadialGradientPaint halo = new RadialGradientPaint(
                    new Point2D.Float(w / 2f, h * 0.25f),
                    240 + pulse,
                    new float[]{0f, 1f},
                    new Color[]{new Color(124, 58, 237, 55), new Color(11, 15, 29, 0)}
            );
            g2.setPaint(halo);
            g2.fillRect(0, 0, w, h / 2);
            if (playerHitFlash > 0) {
                g2.setColor(new Color(239, 68, 68, (int) (playerHitFlash * 90)));
                g2.fillRect(0, 0, w, h);
            }
            for (Particle p : particles) {
                g2.setColor(new Color(p.color.getRed(), p.color.getGreen(), p.color.getBlue(),
                        Math.min(255, p.life * 3)));
                g2.fillOval((int) p.x, (int) p.y, 4, 4);
            }
            drawEnemySection(g2, w, h);
            drawCombatLogOverlay(g2, h);
            drawActionBanner(g2, w, h);
            drawPlayerHud(g2, w, h);
            drawHandCards(g2, w, h);
            for (FloatingText ft : floatingTexts) {
                int alpha = Math.min(255, ft.life * 5);
                g2.setFont(new Font("SansSerif", Font.BOLD, 18));
                g2.setColor(new Color(0, 0, 0, alpha));
                g2.drawString(ft.text, (int) ft.x + 2, (int) ft.y + 2);
                g2.setColor(new Color(ft.color.getRed(), ft.color.getGreen(), ft.color.getBlue(), alpha));
                g2.drawString(ft.text, (int) ft.x, (int) ft.y);
            }
            g2.dispose();
        }
        private void drawEnemySection(Graphics2D g2, int w, int h) {
            int cx = w / 2;
            int cy = (int) (h * 0.24 + Math.sin(animTime * 2.0) * 6 + enemyLungeOffset);
            g2.setFont(new Font("SansSerif", Font.BOLD, 13));
            g2.setColor(ACCENT_PURPLE);
            drawCenteredString(g2, "DEPTH " + stage + " / " + MAX_STAGES, cx, 28);
            g2.setFont(new Font("SansSerif", Font.BOLD, 24));
            g2.setColor(Color.WHITE);
            drawCenteredString(g2, enemy.name, cx, 55);
            drawProceduralBoss(g2, enemy.bossType, cx, cy + 35);
            int barW = 280;
            int barX = cx - barW / 2;
            int barY = cy + 105;
            drawProgressBar(g2, barX, barY, barW, 20, enemy.hp, enemy.maxHp, ACCENT_RED,
                    "HP: " + enemy.hp + " / " + enemy.maxHp);
            if (enemy.shield > 0) {
                drawProgressBar(g2, barX, barY + 25, barW, 16, enemy.shield, 40, ACCENT_CYAN,
                        "Clarity Shield: " + enemy.shield);
            }
            String intentStr = enemy.intentIsSpecial
                    ? "SPECIAL: " + enemy.specialName()
                    : (enemy.intentIsAttack
                    ? "INTENT: ATTACK " + enemy.intentValue + " DMG"
                    : "INTENT: SHIELD +" + enemy.intentValue);
            Color intentCol = enemy.intentIsSpecial ? ACCENT_GOLD
                    : (enemy.intentIsAttack ? ACCENT_RED : ACCENT_CYAN);
            g2.setFont(new Font("SansSerif", Font.BOLD, 13));
            int badgeW = g2.getFontMetrics().stringWidth(intentStr) + 24;
            g2.setColor(new Color(15, 23, 42, 210));
            g2.fillRoundRect(cx - badgeW / 2, barY + (enemy.shield > 0 ? 48 : 28), badgeW, 26, 12, 12);
            g2.setColor(intentCol);
            g2.drawRoundRect(cx - badgeW / 2, barY + (enemy.shield > 0 ? 48 : 28), badgeW, 26, 12, 12);
            drawCenteredString(g2, intentStr, cx, barY + (enemy.shield > 0 ? 65 : 45));
        }
        private void drawProceduralBoss(Graphics2D g2, int type, int cx, int cy) {
            Color coreColor = enemyHitFlash > 0 ? Color.WHITE : new Color(30, 20, 50);
            Color glowColor = enemyHitFlash > 0 ? Color.WHITE : ACCENT_PURPLE;
            g2.setColor(coreColor);
            switch (type) {
                case 1:
                    g2.fillOval(cx - 42, cy - 32, 84, 64);
                    g2.setStroke(new BasicStroke(3f));
                    g2.setColor(glowColor);
                    for (int i = -2; i <= 2; i++) {
                        g2.drawLine(cx + i * 14, cy, cx + i * 28, cy + 35);
                        g2.drawLine(cx + i * 14, cy - 10, cx + i * 26, cy - 38);
                    }
                    g2.setColor(ACCENT_RED);
                    g2.fillOval(cx - 18, cy - 8, 10, 10);
                    g2.fillOval(cx + 8, cy - 8, 10, 10);
                    g2.fillOval(cx - 4, cy - 18, 8, 8);
                    break;
                case 2:
                    Polygon mirror = new Polygon(
                            new int[]{cx, cx + 42, cx + 28, cx - 28, cx - 42},
                            new int[]{cy - 48, cy - 12, cy + 42, cy + 42, cy - 12}, 5);
                    g2.fillPolygon(mirror);
                    g2.setColor(ACCENT_CYAN);
                    g2.setStroke(new BasicStroke(2.5f));
                    g2.drawPolygon(mirror);
                    g2.drawLine(cx - 10, cy - 35, cx + 15, cy + 30);
                    g2.fillOval(cx - 20, cy - 10, 12, 6);
                    g2.fillOval(cx + 8, cy - 10, 12, 6);
                    break;
                case 3:
                    Polygon topTri = new Polygon(new int[]{cx - 38, cx + 38, cx}, new int[]{cy - 42, cy - 42, cy}, 3);
                    Polygon botTri = new Polygon(new int[]{cx - 38, cx + 38, cx}, new int[]{cy + 42, cy + 42, cy}, 3);
                    g2.fillPolygon(topTri);
                    g2.fillPolygon(botTri);
                    g2.setColor(ACCENT_GOLD);
                    g2.setStroke(new BasicStroke(2.5f));
                    g2.drawPolygon(topTri);
                    g2.drawPolygon(botTri);
                    break;
                case 4:
                    g2.fillRoundRect(cx - 35, cy - 52, 70, 96, 40, 40);
                    g2.setColor(ACCENT_RED);
                    g2.fillOval(cx - 16, cy - 26, 9, 14);
                    g2.fillOval(cx + 7, cy - 26, 9, 14);
                    break;
                default:
                    g2.setColor(new Color(15, 10, 30));
                    g2.fillOval(cx - 50, cy - 50, 100, 100);
                    g2.setColor(ACCENT_PURPLE);
                    g2.setStroke(new BasicStroke(3f));
                    g2.drawOval(cx - 65, cy - 22, 130, 44);
                    g2.drawOval(cx - 22, cy - 65, 44, 130);
                    g2.setColor(ACCENT_RED);
                    g2.fillOval(cx - 22, cy - 14, 44, 28);
                    g2.setColor(Color.BLACK);
                    g2.fillOval(cx - 6, cy - 12, 12, 24);
                    break;
            }
        }
        private void drawCombatLogOverlay(Graphics2D g2, int h) {
            int boxX = 20;
            int boxY = 24;
            int boxW = Math.min(350, getWidth() - 40);
            int lineHeight = 15;
            int textWidth = boxW - 24;
            g2.setFont(new Font("Monospaced", Font.PLAIN, 11));
            FontMetrics metrics = g2.getFontMetrics();
            List<List<String>> visibleEntries = new ArrayList<>();
            int visibleLineCount = 0;
            for (int i = recentLogs.size() - 1; i >= 0; i--) {
                List<String> wrapped = wrapLogEntry(recentLogs.get(i), metrics, textWidth);
                visibleEntries.add(wrapped);
                visibleLineCount += wrapped.size();
            }
            Collections.reverse(visibleEntries);
            int boxH = 42 + Math.max(1, visibleLineCount) * lineHeight;
            g2.setColor(new Color(15, 23, 42, 185));
            g2.fillRoundRect(boxX, boxY, boxW, boxH, 12, 12);
            g2.setColor(new Color(71, 85, 105, 150));
            g2.drawRoundRect(boxX, boxY, boxW, boxH, 12, 12);
            g2.setFont(new Font("SansSerif", Font.BOLD, 11));
            g2.setColor(ACCENT_PURPLE);
            g2.drawString("DREAM LOG", boxX + 12, boxY + 18);
            g2.setColor(new Color(226, 232, 240));
            int lineY = boxY + 36;
            for (List<String> entryLines : visibleEntries) {
                for (String line : entryLines) {
                    g2.drawString(line, boxX + 12, lineY);
                    lineY += lineHeight;
                }
            }
        }
        private List<String> wrapLogEntry(String text, FontMetrics metrics, int maxWidth) {
            List<String> lines = new ArrayList<>();
            StringBuilder line = new StringBuilder();
            for (String word : text.split("\\s+")) {
                String candidate = line.length() == 0 ? word : line + " " + word;
                if (line.length() > 0 && metrics.stringWidth(candidate) > maxWidth) {
                    lines.add(line.toString());
                    line.setLength(0);
                }
                if (metrics.stringWidth(word) <= maxWidth) {
                    if (line.length() > 0) line.append(' ');
                    line.append(word);
                } else {
                    for (int start = 0; start < word.length();) {
                        int end = start + 1;
                        while (end <= word.length()
                                && metrics.stringWidth(word.substring(start, end)) <= maxWidth) end++;
                        end = Math.max(start + 1, end - 1);
                        if (line.length() > 0) {
                            lines.add(line.toString());
                            line.setLength(0);
                        }
                        lines.add(word.substring(start, end));
                        start = end;
                    }
                }
            }
            if (line.length() > 0) lines.add(line.toString());
            return lines;
        }
        private void drawActionBanner(Graphics2D g2, int w, int h) {
            int bannerY = (int) (h * 0.49);
            int bannerW = 540;
            int bannerH = 34;
            int bannerX = w / 2 - bannerW / 2;
            g2.setColor(new Color(15, 23, 42, 225));
            g2.fillRoundRect(bannerX, bannerY, bannerW, bannerH, 16, 16);
            g2.setColor(bannerAccent);
            g2.setStroke(new BasicStroke(2f));
            g2.drawRoundRect(bannerX, bannerY, bannerW, bannerH, 16, 16);
            g2.setFont(new Font("SansSerif", Font.BOLD, 14));
            g2.setColor(Color.WHITE);
            drawCenteredString(g2, bannerText, w / 2, bannerY + 22);
        }
        private void drawPlayerHud(Graphics2D g2, int w, int h) {
            int hudY = (int) (h * 0.56);
            drawProgressBar(g2, 24, hudY, 220, 22, player.hp, player.maxHp, ACCENT_GREEN,
                    "Sanity: " + player.hp + " / " + player.maxHp);
            drawProgressBar(g2, 24, hudY + 28, 220, 18, player.shield, 40, ACCENT_CYAN,
                    "Clarity: " + player.shield);
            int orbStartX = w / 2 - 90;
            g2.setFont(new Font("SansSerif", Font.BOLD, 12));
            g2.setColor(resonance >= MAX_RESONANCE ? ACCENT_RED : ACCENT_GOLD);
            String resTitle = resonance >= MAX_RESONANCE
                    ? "RESONANCE: " + resonance + "/6 (OVERLOAD RISK!)"
                    : "RESONANCE: " + resonance + " / " + MAX_RESONANCE;
            drawCenteredString(g2, resTitle, w / 2, hudY + 12);
            for (int i = 0; i < MAX_RESONANCE; i++) {
                int ox = orbStartX + i * 32;
                int oy = hudY + 22;
                if (i < resonance) {
                    g2.setColor(resonance >= MAX_RESONANCE ? ACCENT_RED : ACCENT_GOLD);
                    g2.fillOval(ox, oy, 20, 20);
                } else {
                    g2.setColor(new Color(51, 65, 85));
                    g2.fillOval(ox, oy, 20, 20);
                }
                g2.setColor(Color.WHITE);
                g2.drawOval(ox, oy, 20, 20);
            }
            g2.setFont(new Font("SansSerif", Font.BOLD, 12));
            g2.setColor(Color.LIGHT_GRAY);
            g2.drawString("Draw: " + drawPile.size() + "   |   Forgotten: " + discardPile.size(), w - 260, hudY + 12);
            endTurnHitbox = new Rectangle(w - 150, hudY + 20, 125, 34);
            drawUiButton(g2, endTurnHitbox, "End Turn", ACCENT_PURPLE, Color.BLACK, hoverEndTurn);
            if (selectedTargetCard != null) {
                cancelHitbox = new Rectangle(w - 265, hudY + 20, 105, 34);
                drawUiButton(g2, cancelHitbox, "Cancel", new Color(71, 85, 105), Color.WHITE, hoverCancel);
            }
        }
        private void drawHandCards(Graphics2D g2, int w, int h) {
            cardHitboxes.clear();
            int count = hand.size();
            if (count == 0) return;
            int cardW = 165;
            int cardH = 235;
            int spacing = Math.min(178, (w - 80) / Math.max(1, count));
            int totalW = (count - 1) * spacing + cardW;
            int startX = (w - totalW) / 2;
            int baseY = h - cardH - 22;
            for (int pass = 0; pass < 2; pass++) {
                for (int i = 0; i < count; i++) {
                    Card c = hand.get(i);
                    boolean isHovered = (c == hoveredCard);
                    if ((pass == 0 && isHovered) || (pass == 1 && !isHovered)) continue;
                    int cx = startX + i * spacing;
                    int cy = baseY - (isHovered ? 24 : 0) - (c == selectedTargetCard ? 16 : 0);
                    Rectangle rect = new Rectangle(cx, cy, cardW, cardH);
                    cardHitboxes.put(c, rect);
                    drawSingleCard(g2, c, rect, isHovered);
                }
            }
        }
        private void drawSingleCard(Graphics2D g2, Card c, Rectangle r, boolean isHovered) {
            boolean isTarget = (c == selectedTargetCard);
            boolean isFuel = (selectedTargetCard != null && !isTarget);
            Color bg = isTarget ? new Color(20, 83, 60)
                    : (isFuel ? new Color(110, 26, 42) : CARD_SURFACE);
            if (isHovered) bg = bg.brighter();
            Color border = isTarget ? ACCENT_GREEN
                    : (isFuel ? ACCENT_RED : (c.cost == 0 ? new Color(148, 163, 184) : ACCENT_PURPLE));
            g2.setColor(new Color(0, 0, 0, 120));
            g2.fillRoundRect(r.x + 4, r.y + 6, r.width, r.height, 16, 16);
            g2.setColor(bg);
            g2.fillRoundRect(r.x, r.y, r.width, r.height, 16, 16);
            g2.setColor(border);
            g2.setStroke(new BasicStroke(isTarget || isFuel || isHovered ? 3f : 1.5f));
            g2.drawRoundRect(r.x, r.y, r.width, r.height, 16, 16);
            String effectiveCost = Integer.toString(c.cost + c.forgetCostPenalty);
            String costTxt = (c.cost == 0 && c.forgetCostPenalty == 0)
                    ? "FREE TO PLAY" : "FORGET " + effectiveCost;
            g2.setColor(new Color(15, 23, 42, 190));
            g2.fillRoundRect(r.x + 12, r.y + 10, r.width - 24, 22, 10, 10);
            g2.setFont(new Font("SansSerif", Font.BOLD, 11));
            g2.setColor(c.cost == 0 ? ACCENT_CYAN : ACCENT_GOLD);
            drawCenteredString(g2, costTxt, r.x + r.width / 2, r.y + 25);
            BufferedImage img = loadCardImage(c);
            if (img != null) {
                g2.drawImage(img, r.x + (r.width - 64) / 2, r.y + 38, 64, 54, null);
            } else {
                g2.setColor(new Color(15, 23, 42, 150));
                g2.fillOval(r.x + r.width / 2 - 24, r.y + 38, 48, 48);
                g2.setFont(new Font("Segoe UI Emoji", Font.PLAIN, 24));
                g2.setColor(Color.WHITE);
                drawCenteredString(g2, c.icon, r.x + r.width / 2, r.y + 70);
            }
            g2.setFont(new Font("SansSerif", Font.BOLD, 13));
            g2.setColor(Color.WHITE);
            drawCenteredString(g2, c.name, r.x + r.width / 2, r.y + 106);
            if (c.lockedThisTurn) {
                g2.setColor(ACCENT_RED);
                g2.setFont(new Font("SansSerif", Font.BOLD, 10));
                drawCenteredString(g2, "LOCKED: FUEL ONLY", r.x + r.width / 2, r.y + 126);
            }
            g2.setColor(new Color(148, 163, 184, 80));
            g2.drawLine(r.x + 14, r.y + 114, r.x + r.width - 14, r.y + 114);
            g2.setFont(new Font("SansSerif", Font.BOLD, 11));
            g2.setColor(ACCENT_GREEN);
            int nextY = drawWrappedText(g2, "PLAY: " + c.playDesc, r.x + 12, r.y + 130, r.width - 24, 14);
            g2.setColor(ACCENT_GOLD);
            drawWrappedText(g2, "FORGET: " + forgetEffect(c), r.x + 12, nextY + 6, r.width - 24, 14);
        }
        private void drawProgressBar(Graphics2D g2, int x, int y, int w, int h, int val, int max, Color fill, String label) {
            g2.setColor(new Color(15, 23, 42, 220));
            g2.fillRoundRect(x, y, w, h, 10, 10);
            int fillW = (int) (w * Math.max(0, Math.min(1.0, (double) val / Math.max(1, max))));
            g2.setColor(fill);
            g2.fillRoundRect(x, y, fillW, h, 10, 10);
            g2.setColor(new Color(255, 255, 255, 90));
            g2.drawRoundRect(x, y, w, h, 10, 10);
            g2.setFont(new Font("SansSerif", Font.BOLD, 11));
            g2.setColor(Color.WHITE);
            drawCenteredString(g2, label, x + w / 2, y + h / 2 + 4);
        }
        private void drawUiButton(Graphics2D g2, Rectangle r, String text, Color bg, Color fg, boolean hover) {
            g2.setColor(hover ? bg.brighter() : bg);
            g2.fillRoundRect(r.x, r.y, r.width, r.height, 12, 12);
            g2.setColor(Color.WHITE);
            g2.drawRoundRect(r.x, r.y, r.width, r.height, 12, 12);
            g2.setFont(new Font("SansSerif", Font.BOLD, 13));
            g2.setColor(fg);
            drawCenteredString(g2, text, r.x + r.width / 2, r.y + r.height / 2 + 5);
        }
        private void drawCenteredString(Graphics2D g2, String text, int cx, int y) {
            int sw = g2.getFontMetrics().stringWidth(text
            );
            g2.drawString(text, cx - sw / 2, y);
        }
        private int drawWrappedText(Graphics2D g2, String text, int x, int y, int maxW, int lineH) {
            FontMetrics fm = g2.getFontMetrics();
            String[] words = text.split(" ");
            StringBuilder line = new StringBuilder();
            for (String word : words) {
                if (fm.stringWidth(line + word) > maxW) {
                    g2.drawString(line.toString(), x, y);
                    line = new StringBuilder(word + " ");
                    y += lineH;
                } else {
                    line.append(word).append(" ");
                }
            }
            if (line.length() > 0) {
                g2.drawString(line.toString(), x, y);
            }
            return y + lineH;
        }
    }
    private BufferedImage loadCardImage(Card card) {
        if (invalidCardImages.contains(card.imagePath)) return null;
        if (cardImages.containsKey(card.imagePath)) return cardImages.get(card.imagePath);
        File imageFile = new File(card.imagePath);
        if (!imageFile.isFile()) return null;
        try {
            BufferedImage image = ImageIO.read(imageFile);
            if (image == null) {
                invalidCardImages.add(card.imagePath);
                return null;
            }
            cardImages.put(card.imagePath, image);
            return image;
        } catch (IOException ex) {
            invalidCardImages.add(card.imagePath);
            return null;
        }
    }
    private void playSound(String effect) {
        if (soundUnavailable) return;
        try {
            Clip clip = soundClips.get(effect);
            if (clip == null) {
                clip = AudioSystem.getClip();
                byte[] audio = createSound(effect);
                AudioFormat format = new AudioFormat(22050f, 16, 1, true, false);
                clip.open(format, audio, 0, audio.length);
                soundClips.put(effect, clip);
            }
            clip.stop();
            clip.setFramePosition(0);
            clip.start();
        } catch (LineUnavailableException | IllegalArgumentException ex) {
            soundUnavailable = true;
            System.err.println("Sound effects unavailable: " + ex.getMessage());
        }
    }
    private void startTheme() {
        try {
            AudioFormat format = new AudioFormat(22050f, 16, 1, true, false);
            byte[] music = createTheme();
            themeClip = AudioSystem.getClip();
            themeClip.open(format, music, 0, music.length);
            try {
                FloatControl gain = (FloatControl) themeClip.getControl(FloatControl.Type.MASTER_GAIN);
                gain.setValue(Math.max(gain.getMinimum(), -22f));
            } catch (IllegalArgumentException ignored) {
            }
            themeClip.loop(Clip.LOOP_CONTINUOUSLY);
        } catch (LineUnavailableException | IllegalArgumentException ex) {
            themeClip = null;
            System.err.println("Background theme unavailable: " + ex.getMessage());
        }
    }
    private void stopTheme() {
        if (themeClip != null) {
            themeClip.stop();
            themeClip.close();
            themeClip = null;
        }
    }
    private byte[] createTheme() {
        int[] melody = {220, 0, 262, 330, 294, 0, 247, 220,
                196, 0, 247, 294, 262, 0, 220, 196};
        int sampleRate = 22050;
        int samplesPerNote = sampleRate * 360 / 1000;
        byte[] audio = new byte[melody.length * samplesPerNote * 2];
        int offset = 0;
        for (int frequency : melody) {
            for (int i = 0; i < samplesPerNote; i++) {
                double envelope = Math.min(1.0, i / 900.0)
                        * Math.min(1.0, (samplesPerNote - i) / 1800.0);
                double tone = Math.sin(2.0 * Math.PI * frequency * i / sampleRate)
                        + 0.22 * Math.sin(4.0 * Math.PI * frequency * i / sampleRate);
                short sample = (short) (tone * envelope * 2300);
                audio[offset++] = (byte) sample;
                audio[offset++] = (byte) (sample >> 8);
            }
        }
        return audio;
    }
    private byte[] createSound(String effect) {
        int[] notes;
        int noteDurationMs;
        switch (effect) {
            case "hover": notes = new int[]{720}; noteDurationMs = 30; break;
            case "select": notes = new int[]{480, 620}; noteDurationMs = 55; break;
            case "play": notes = new int[]{520, 760}; noteDurationMs = 75; break;
            case "forget": notes = new int[]{420, 290}; noteDurationMs = 80; break;
            case "error": notes = new int[]{190}; noteDurationMs = 110; break;
            case "hit": notes = new int[]{150, 110}; noteDurationMs = 85; break;
            case "shield": notes = new int[]{510, 680}; noteDurationMs = 75; break;
            case "gameover": notes = new int[]{360, 260, 180}; noteDurationMs = 150; break;
            case "victory": notes = new int[]{520, 660, 820}; noteDurationMs = 100; break;
            default: throw new IllegalArgumentException("Unknown sound effect: " + effect);
        }
        int sampleRate = 22050;
        int samplesPerNote = sampleRate * noteDurationMs / 1000;
        byte[] audio = new byte[samplesPerNote * notes.length * 2];
        int offset = 0;
        for (int frequency : notes) {
            for (int i = 0; i < samplesPerNote; i++) {
                double envelope = Math.min(1.0, i / 180.0)
                        * Math.min(1.0, (samplesPerNote - i) / 700.0);
                short sample = (short) (Math.sin(2.0 * Math.PI * frequency * i / sampleRate)
                        * envelope * 5000);
                audio[offset++] = (byte) sample;
                audio[offset++] = (byte) (sample >> 8);
            }
        }
        return audio;
    }
    static class Card {
        final String name, icon, playDesc, discardDesc, imagePath;
        final String instanceId;
        final int cost;
        final BiConsumer<Entity, Entity> playAction;
        final BiConsumer<Entity, Entity> discardAction;
        int forgetCostPenalty;
        boolean lockedThisTurn;
        Card(String name, String icon, int cost, String playDesc, String discardDesc,
             BiConsumer<Entity, Entity> playAction, BiConsumer<Entity, Entity> discardAction) {
            this(name, icon, cost, playDesc, discardDesc, playAction, discardAction,
                    "assets/cards/" + name.toLowerCase(Locale.ROOT).replace(' ', '-') + ".png");
        }
        Card(String name, String icon, int cost, String playDesc, String discardDesc,
             BiConsumer<Entity, Entity> playAction, BiConsumer<Entity, Entity> discardAction,
             String imagePath) {
            this(name, icon, cost, playDesc, discardDesc, playAction, discardAction,
                    imagePath, UUID.randomUUID().toString());
        }
        Card(String name, String icon, int cost, String playDesc, String discardDesc,
             BiConsumer<Entity, Entity> playAction, BiConsumer<Entity, Entity> discardAction,
             String imagePath, String instanceId) {
            this.name = name;
            this.icon = icon;
            this.cost = cost;
            this.playDesc = playDesc;
            this.discardDesc = discardDesc;
            this.playAction = playAction;
            this.discardAction = discardAction;
            this.imagePath = imagePath;
            this.instanceId = instanceId;
        }
        void play(Entity p, Entity e) { playAction.accept(p, e); }
        void onDiscard(Entity p, Entity e) { discardAction.accept(p, e); }
    }
    class Entity {
        String name;
        int hp, maxHp, shield;
        boolean isPlayer;
        Entity(String name, int maxHp, boolean isPlayer) {
            this.name = name;
            this.maxHp = maxHp;
            this.hp = maxHp;
            this.isPlayer = isPlayer;
        }
        void addShield(int amt) {
            if (amt <= 0) return;
            shield += amt;
            float x = isPlayer ? 130f : canvas.getWidth() * 0.5f;
            float y = isPlayer ? canvas.getHeight() * 0.54f : canvas.getHeight() * 0.25f;
            spawnFloatingText("+" + amt + " Clarity", x, y, ACCENT_CYAN);
        }
        void heal(int amt) {
            if (amt <= 0) return;
            hp = Math.min(maxHp, hp + amt);
            float x = isPlayer ? 130f : canvas.getWidth() * 0.5f;
            float y = isPlayer ? canvas.getHeight() * 0.52f : canvas.getHeight() * 0.25f;
            spawnFloatingText("+" + amt + (isPlayer ? " Sanity" : " HP"), x, y, ACCENT_GREEN);
        }
        void loseDirectHp(int amt) {
            hp = Math.max(1, hp - amt);
            if (isPlayer) {
                playerHitFlash = 0.8f;
                shakeIntensity = 6f;
                spawnFloatingText("-" + amt + " Sanity", 130f, canvas.getHeight() * 0.52f, ACCENT_RED);
            }
        }
        void takeUnshieldableDamage(int amt) {
            if (amt <= 0) return;
            hp = Math.max(0, hp - amt);
            if (isPlayer) {
                playerHitFlash = 1.0f;
                shakeIntensity = 10f;
                spawnFloatingText("-" + amt + " Sanity", 130f,
                        canvas.getHeight() * 0.52f, ACCENT_RED);
            }
        }
        void takeDamage(int dmg) {
            if (dmg <= 0) return;
            int absorbed = Math.min(shield, dmg);
            shield -= absorbed;
            int remaining = dmg - absorbed;
            hp = Math.max(0, hp - remaining);
            float x = isPlayer ? 130f : canvas.getWidth() * 0.5f;
            float y = isPlayer ? canvas.getHeight() * 0.52f : canvas.getHeight() * 0.26f;
            if (isPlayer) {
                playerHitFlash = 1.0f;
                shakeIntensity = 10f;
            } else {
                enemyHitFlash = 1.0f;
                shakeIntensity = 7f;
                spawnBurst(x, y, ACCENT_PURPLE, 18);
            }
            if (remaining > 0) {
                spawnFloatingText("-" + remaining, x, y, ACCENT_RED);
            } else if (absorbed > 0) {
                spawnFloatingText("BLOCKED (" + absorbed + ")", x, y, ACCENT_CYAN);
            }
        }
    }
    class Enemy extends Entity {
        int baseAtk, baseDef, bossType;
        boolean intentIsAttack = true;
        boolean intentIsSpecial;
        int intentValue;
        int turnCount;
        int specialCount;
        int specialIndex;
        Random rng = new Random();
        Enemy(String name, int maxHp, int baseAtk, int baseDef, int bossType) {
            super(name, maxHp, false);
            this.baseAtk = baseAtk;
            this.baseDef = baseDef;
            this.bossType = bossType;
        }
        void rollNextIntent() {
            turnCount++;
            if (turnCount == 2 || (turnCount - 2) % 3 == 0) {
                intentIsSpecial = true;
                specialIndex = specialCount++ % 2;
                return;
            }
            intentIsSpecial = false;
            intentIsAttack = rng.nextInt(100) < 65;
            intentValue = intentIsAttack ? baseAtk + rng.nextInt(4) : baseDef + rng.nextInt(4);
        }
        String specialName() {
            switch (bossType) {
                case 1: return specialIndex == 0 ? "Whisper of Hesitation" : "Lingering Shadow";
                case 2: return specialIndex == 0 ? "Mirror Mimicry" : "Shattered Gaze";
                case 3: return specialIndex == 0 ? "Dredge the Past" : "Tangled Threads";
                case 4: return specialIndex == 0 ? "Crushing Weight" : "Suffocating Dread";
                default: return specialIndex == 0 ? "Resonance Siphon" : "Oblivion Gaze";
            }
        }
        String specialTelegraph() {
            switch (bossType) {
                case 1:
                    return specialIndex == 0 ? "Forget cost +1 on a random card next turn"
                            : "adds a Doubt curse to your Forgotten pile";
                case 2:
                    return specialIndex == 0 ? "copies your Clarity"
                            : "6 damage and a random discard next turn";
                case 3:
                    return specialIndex == 0 ? "2 damage per Forgotten card; returns 2"
                            : "locks your highest-cost card next turn";
                case 4:
                    return specialIndex == 0 ? "blocks extra draws next turn"
                            : "12 damage; 3 Resonance lets Clarity block it";
                default:
                    return specialIndex == 0 ? "steals up to 3 Resonance (+5 HP and +3 Attack each)"
                            : "exiles your leftmost card; defeat it within 3 turns";
            }
        }
    }
    static class FloatingText {
        String text;
        float x, y;
        Color color;
        int life;
        FloatingText(String text, float x, float y, Color color, int life) {
            this.text = text;
            this.x = x;
            this.y = y;
            this.color = color;
            this.life = life;
        }
    }
    static class Particle {
        float x, y, vx, vy;
        Color color;
        int life;
        Particle(float x, float y, float vx, float vy, Color color, int life) {
            this.x = x;
            this.y = y;
            this.vx = vx;
            this.vy = vy;
            this.color = color;
            this.life = life;
        }
    }
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new HauntedMemories().setVisible(true));
    }
}