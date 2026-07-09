import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;
import java.io.BufferedWriter;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.LineEvent;
import javax.sound.sampled.LineUnavailableException;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.Timer;

public class SnakeGame extends JPanel implements ActionListener, KeyListener {
    private enum GameState {
        MENU,
        SETTINGS,
        LEADERBOARD,
        PLAYING,
        PAUSED,
        GAME_OVER
    }

    private enum Difficulty {
        EASY(135, 5, 0.045),
        NORMAL(100, 9, 0.060),
        HARD(72, 14, 0.082);

        final int delayMs;
        final int obstacleCount;
        final double powerUpChance;

        Difficulty(int delayMs, int obstacleCount, double powerUpChance) {
            this.delayMs = delayMs;
            this.obstacleCount = obstacleCount;
            this.powerUpChance = powerUpChance;
        }
    }

    private enum PowerUpType {
        SPEED,
        SHIELD,
        BONUS
    }

    private static class Tile {
        int x;
        int y;

        Tile(int x, int y) {
            this.x = x;
            this.y = y;
        }
    }

    private static class PowerUp {
        final int x;
        final int y;
        final PowerUpType type;

        PowerUp(int x, int y, PowerUpType type) {
            this.x = x;
            this.y = y;
            this.type = type;
        }
    }

    private static class Particle {
        double x;
        double y;
        double vx;
        double vy;
        float life;
        final float maxLife;
        final float size;
        final Color color;

        Particle(double x, double y, double vx, double vy, float life, float size, Color color) {
            this.x = x;
            this.y = y;
            this.vx = vx;
            this.vy = vy;
            this.life = life;
            this.maxLife = life;
            this.size = size;
            this.color = color;
        }

        boolean update(double deltaMs) {
            double deltaSeconds = deltaMs / 1000.0;
            x += vx * deltaSeconds;
            y += vy * deltaSeconds;
            life -= deltaSeconds;
            return life > 0f;
        }
    }

    private static class ScoreEntry {
        final String name;
        final int score;
        final long timestamp;

        ScoreEntry(String name, int score, long timestamp) {
            this.name = name;
            this.score = score;
            this.timestamp = timestamp;
        }
    }

    private static final int TILE_SIZE = 25;
    private static final int FRAME_DELAY_MS = 16;
    private static final int MAX_PARTICLES = 240;
    private static final int SAMPLE_RATE = 44100;
    private static final Path LEADERBOARD_PATH = Paths.get(System.getProperty("user.home"), ".snakegame-leaderboard.txt");

    private final JFrame frame;
    private final Random random = new Random();
    private final Timer gameLoop;
    private final List<Tile> snakeBody = new ArrayList<>();
    private final List<Tile> previousSnakeBody = new ArrayList<>();
    private final List<Tile> obstacles = new ArrayList<>();
    private final List<Particle> particles = new ArrayList<>();
    private final List<ScoreEntry> leaderboard = new ArrayList<>();

    private GameState state = GameState.MENU;
    private Difficulty difficulty = Difficulty.NORMAL;

    private int boardWidth;
    private int boardHeight;
    private int windowedWidth;
    private int windowedHeight;
    private int score;
    private int highScore;
    private int directionX = 1;
    private int directionY = 0;
    private int requestedDirectionX = 1;
    private int requestedDirectionY = 0;
    private int shieldCharges;
    private long speedBoostUntilMs;
    private long gameOverStartedAtMs;
    private double animationProgress = 1.0;
    private double accumulatorMs = 0.0;
    private long lastFrameNs = System.nanoTime();
    private boolean roundSaved;
    private boolean fullscreen;
    private boolean musicEnabled = true;
    private boolean sfxEnabled = true;

    private Tile snakeHead;
    private Tile previousSnakeHead;
    private Tile food;
    private PowerUp powerUp;
    private Clip musicClip;

    private JButton playButton;
    private JButton settingsButton;
    private JButton leaderboardButton;
    private JButton fullscreenButton;
    private JButton resumeButton;
    private JButton restartButton;
    private JButton menuButton;
    private JButton backButton;
    private JButton easyButton;
    private JButton normalButton;
    private JButton hardButton;
    private JButton musicButton;
    private JButton sfxButton;
    private JButton clearLeaderboardButton;

    SnakeGame(JFrame frame, int boardWidth, int boardHeight) {
        this.frame = frame;
        this.boardWidth = boardWidth;
        this.boardHeight = boardHeight;
        this.windowedWidth = boardWidth;
        this.windowedHeight = boardHeight;

        setPreferredSize(new Dimension(boardWidth, boardHeight));
        setBackground(Color.BLACK);
        setLayout(null);
        setFocusable(true);
        setFocusTraversalKeysEnabled(false);
        addKeyListener(this);

        createButtons();
        loadLeaderboard();
        resetRound(false);
        updateButtonState();
        updateButtonText();
        updateMusicPlayback();

        gameLoop = new Timer(FRAME_DELAY_MS, this);
        gameLoop.start();
    }

    private void createButtons() {
        playButton = createButton("Play", () -> startGame());
        settingsButton = createButton("Settings", () -> openSettings());
        leaderboardButton = createButton("Leaderboard", () -> openLeaderboard());
        fullscreenButton = createButton("Fullscreen", () -> toggleFullscreen());
        resumeButton = createButton("Resume", () -> togglePause());
        restartButton = createButton("Restart", () -> startGame());
        menuButton = createButton("Main Menu", () -> openMenu());
        backButton = createButton("Back", () -> openMenu());
        easyButton = createButton("Easy", () -> setDifficulty(Difficulty.EASY));
        normalButton = createButton("Normal", () -> setDifficulty(Difficulty.NORMAL));
        hardButton = createButton("Hard", () -> setDifficulty(Difficulty.HARD));
        musicButton = createButton("Music", () -> toggleMusic());
        sfxButton = createButton("Sound FX", () -> toggleSfx());
        clearLeaderboardButton = createButton("Clear Leaderboard", () -> clearLeaderboard());

        layoutButtons();
    }

    private JButton createButton(String text, Runnable action) {
        JButton button = new JButton(text);
        button.setFocusPainted(false);
        button.setForeground(new Color(235, 246, 255));
        button.setBackground(new Color(18, 28, 48, 220));
        button.setOpaque(true);
        button.setBorderPainted(false);
        button.setContentAreaFilled(true);
        button.setFont(new Font("Segoe UI", Font.BOLD, 15));
        button.addActionListener(e -> {
            playClickSound();
            action.run();
            requestFocusInWindow();
        });
        add(button);
        return button;
    }

    private void layoutButtons() {
        int centerX = boardWidth / 2;
        int menuTop = Math.max(240, boardHeight / 2 - 40);

        playButton.setBounds(centerX - 110, menuTop, 220, 42);
        settingsButton.setBounds(centerX - 110, menuTop + 52, 220, 42);
        leaderboardButton.setBounds(centerX - 110, menuTop + 104, 220, 42);
        fullscreenButton.setBounds(centerX - 110, menuTop + 156, 220, 42);

        resumeButton.setBounds(boardWidth - 280, 18, 120, 34);
        restartButton.setBounds(boardWidth - 150, 18, 120, 34);
        menuButton.setBounds(18, 18, 120, 34);

        backButton.setBounds(18, 18, 120, 34);
        easyButton.setBounds(centerX - 170, menuTop + 58, 100, 38);
        normalButton.setBounds(centerX - 50, menuTop + 58, 100, 38);
        hardButton.setBounds(centerX + 70, menuTop + 58, 100, 38);
        musicButton.setBounds(centerX - 170, menuTop + 116, 150, 38);
        sfxButton.setBounds(centerX - 10, menuTop + 116, 150, 38);
        clearLeaderboardButton.setBounds(centerX - 120, menuTop + 174, 240, 38);
    }

    private void updateButtonState() {
        playButton.setVisible(state == GameState.MENU);
        settingsButton.setVisible(state == GameState.MENU);
        leaderboardButton.setVisible(state == GameState.MENU);
        fullscreenButton.setVisible(state == GameState.MENU);

        resumeButton.setVisible(state == GameState.PLAYING || state == GameState.PAUSED || state == GameState.GAME_OVER);
        restartButton.setVisible(state == GameState.PLAYING || state == GameState.PAUSED || state == GameState.GAME_OVER);
        menuButton.setVisible(state == GameState.PLAYING || state == GameState.PAUSED || state == GameState.GAME_OVER);

        backButton.setVisible(state == GameState.SETTINGS || state == GameState.LEADERBOARD);
        easyButton.setVisible(state == GameState.SETTINGS);
        normalButton.setVisible(state == GameState.SETTINGS);
        hardButton.setVisible(state == GameState.SETTINGS);
        musicButton.setVisible(state == GameState.SETTINGS);
        sfxButton.setVisible(state == GameState.SETTINGS);
        clearLeaderboardButton.setVisible(state == GameState.LEADERBOARD);

        updateButtonText();
    }

    private void updateButtonText() {
        fullscreenButton.setText(fullscreen ? "Windowed" : "Fullscreen");
        musicButton.setText(musicEnabled ? "Music: On" : "Music: Off");
        sfxButton.setText(sfxEnabled ? "Sound FX: On" : "Sound FX: Off");

        easyButton.setText(difficulty == Difficulty.EASY ? "Easy \u25CF" : "Easy");
        normalButton.setText(difficulty == Difficulty.NORMAL ? "Normal \u25CF" : "Normal");
        hardButton.setText(difficulty == Difficulty.HARD ? "Hard \u25CF" : "Hard");

        if (state == GameState.PAUSED) {
            resumeButton.setText("Resume");
        } else {
            resumeButton.setText("Pause");
        }
    }

    private void openMenu() {
        resetRound(false);
        state = GameState.MENU;
        updateButtonState();
        updateMusicPlayback();
    }

    private void openSettings() {
        state = GameState.SETTINGS;
        updateButtonState();
    }

    private void openLeaderboard() {
        state = GameState.LEADERBOARD;
        updateButtonState();
    }

    private void setDifficulty(Difficulty newDifficulty) {
        difficulty = newDifficulty;
        updateButtonState();
    }

    private void toggleMusic() {
        musicEnabled = !musicEnabled;
        updateButtonState();
        updateMusicPlayback();
    }

    private void toggleSfx() {
        sfxEnabled = !sfxEnabled;
        updateButtonState();
    }

    private void togglePause() {
        if (state == GameState.PLAYING) {
            state = GameState.PAUSED;
        } else if (state == GameState.PAUSED) {
            state = GameState.PLAYING;
        }
        updateButtonState();
        requestFocusInWindow();
    }

    private void startGame() {
        resetRound(true);
        state = GameState.PLAYING;
        updateButtonState();
        updateMusicPlayback();
        requestFocusInWindow();
    }

    private void resetRound(boolean playing) {
        score = 0;
        shieldCharges = 0;
        speedBoostUntilMs = 0L;
        roundSaved = false;
        accumulatorMs = 0.0;
        animationProgress = 1.0;
        directionX = 1;
        directionY = 0;
        requestedDirectionX = 1;
        requestedDirectionY = 0;
        particles.clear();
        obstacles.clear();
        powerUp = null;
        snakeHead = new Tile(Math.max(4, getColumns() / 2), Math.max(4, getRows() / 2));
        previousSnakeHead = new Tile(snakeHead.x, snakeHead.y);
        snakeBody.clear();
        generateObstacles();
        placeFood();
        spawnInitialPowerUp();
        if (!playing) {
            gameOverStartedAtMs = 0L;
        }
    }

    private void spawnInitialPowerUp() {
        if (random.nextDouble() < 0.35) {
            spawnPowerUp();
        }
    }

    private void clearLeaderboard() {
        leaderboard.clear();
        highScore = 0;
        saveLeaderboard();
        updateButtonState();
    }

    private void loadLeaderboard() {
        leaderboard.clear();
        if (!Files.exists(LEADERBOARD_PATH)) {
            highScore = 0;
            return;
        }

        try {
            List<String> lines = Files.readAllLines(LEADERBOARD_PATH, StandardCharsets.UTF_8);
            for (String line : lines) {
                String[] parts = line.split("\\|");
                if (parts.length < 3) {
                    continue;
                }

                String name = parts[0].trim();
                int scoreValue = Integer.parseInt(parts[1].trim());
                long timestamp = Long.parseLong(parts[2].trim());
                leaderboard.add(new ScoreEntry(name, scoreValue, timestamp));
            }
            leaderboard.sort(Comparator.comparingInt((ScoreEntry entry) -> entry.score).reversed()
                    .thenComparingLong(entry -> entry.timestamp));
            trimLeaderboard();
            highScore = leaderboard.isEmpty() ? 0 : leaderboard.get(0).score;
        } catch (IOException | NumberFormatException ex) {
            leaderboard.clear();
            highScore = 0;
        }
    }

    private void saveLeaderboard() {
        try {
            if (LEADERBOARD_PATH.getParent() != null) {
                Files.createDirectories(LEADERBOARD_PATH.getParent());
            }

            try (BufferedWriter writer = Files.newBufferedWriter(LEADERBOARD_PATH, StandardCharsets.UTF_8)) {
                for (ScoreEntry entry : leaderboard) {
                    writer.write(entry.name + "|" + entry.score + "|" + entry.timestamp);
                    writer.newLine();
                }
            }
        } catch (IOException ex) {
            // Persistence is best effort.
        }
    }

    private void recordScore() {
        if (score <= 0) {
            return;
        }

        leaderboard.add(new ScoreEntry("Player", score, System.currentTimeMillis()));
        leaderboard.sort(Comparator.comparingInt((ScoreEntry entry) -> entry.score).reversed()
                .thenComparingLong(entry -> entry.timestamp));
        trimLeaderboard();
        highScore = leaderboard.isEmpty() ? score : Math.max(highScore, leaderboard.get(0).score);
        saveLeaderboard();
    }

    private void trimLeaderboard() {
        while (leaderboard.size() > 8) {
            leaderboard.remove(leaderboard.size() - 1);
        }
    }

    private void updateMusicPlayback() {
        if (!musicEnabled) {
            stopMusic();
            updateButtonText();
            return;
        }

        try {
            if (musicClip == null || !musicClip.isOpen()) {
                musicClip = createMusicClip();
            }
            if (!musicClip.isRunning()) {
                musicClip.setFramePosition(0);
                musicClip.loop(Clip.LOOP_CONTINUOUSLY);
            }
        } catch (Exception ex) {
            musicEnabled = false;
            stopMusic();
        }

        updateButtonText();
    }

    private void stopMusic() {
        if (musicClip != null) {
            musicClip.stop();
            musicClip.close();
            musicClip = null;
        }
    }

    private Clip createMusicClip() throws LineUnavailableException {
        double[] melody = new double[] {
                392.00, 0.0, 523.25, 0.0, 659.25, 0.0, 523.25, 0.0,
                440.00, 0.0, 587.33, 0.0, 698.46, 0.0, 587.33, 0.0,
                392.00, 0.0, 493.88, 0.0, 587.33, 0.0, 493.88, 0.0,
                349.23, 0.0, 440.00, 0.0, 523.25, 0.0, 440.00, 0.0
        };
        int[] durations = new int[] {
                180, 70, 180, 70, 210, 80, 180, 120,
                180, 70, 180, 70, 210, 80, 180, 120,
                180, 70, 180, 70, 210, 80, 180, 120,
                180, 70, 180, 70, 210, 80, 180, 180
        };

        byte[] audioData = synthesizeMelody(melody, durations, 0.12);
        AudioFormat format = new AudioFormat(SAMPLE_RATE, 16, 1, true, false);
        Clip clip = AudioSystem.getClip();
        clip.open(format, audioData, 0, audioData.length);
        clip.addLineListener(event -> {
            if (event.getType() == LineEvent.Type.STOP && !clip.isRunning()) {
                if (clip.isOpen()) {
                    clip.close();
                }
            }
        });
        return clip;
    }

    private byte[] synthesizeMelody(double[] frequencies, int[] durationsMs, double volume) {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        for (int i = 0; i < frequencies.length; i++) {
            double frequency = frequencies[i];
            int durationMs = durationsMs[i];
            int samples = Math.max(1, (int) ((long) SAMPLE_RATE * durationMs / 1000L));
            for (int sampleIndex = 0; sampleIndex < samples; sampleIndex++) {
                double sampleValue = 0.0;
                if (frequency > 0.0) {
                    double phase = 2.0 * Math.PI * frequency * sampleIndex / SAMPLE_RATE;
                    double attack = Math.min(1.0, sampleIndex / (SAMPLE_RATE * 0.01));
                    double release = Math.min(1.0, (samples - sampleIndex) / (SAMPLE_RATE * 0.02));
                    double envelope = Math.min(attack, release);
                    sampleValue = Math.sin(phase) * envelope * volume;
                }

                short pcm = (short) Math.max(Short.MIN_VALUE,
                        Math.min(Short.MAX_VALUE, (int) (sampleValue * Short.MAX_VALUE)));
                output.write(pcm & 0xff);
                output.write((pcm >> 8) & 0xff);
            }
        }
        return output.toByteArray();
    }

    private void playClickSound() {
        if (sfxEnabled) {
            playToneSequence(new double[] { 880.0, 1174.66 }, new int[] { 35, 45 }, 0.06);
        }
    }

    private void playEatSound() {
        if (sfxEnabled) {
            playToneSequence(new double[] { 523.25, 659.25, 783.99 }, new int[] { 45, 45, 65 }, 0.08);
        }
    }

    private void playPowerUpSound() {
        if (sfxEnabled) {
            playToneSequence(new double[] { 880.0, 988.0, 1174.66 }, new int[] { 55, 55, 85 }, 0.08);
        }
    }

    private void playGameOverSound() {
        if (sfxEnabled) {
            playToneSequence(new double[] { 392.0, 311.13, 261.63 }, new int[] { 120, 140, 180 }, 0.10);
        }
    }

    private void playToneSequence(double[] frequencies, int[] durationsMs, double volume) {
        try {
            byte[] audioData = synthesizeMelody(frequencies, durationsMs, volume);
            AudioFormat format = new AudioFormat(SAMPLE_RATE, 16, 1, true, false);
            final Clip clip = AudioSystem.getClip();
            clip.open(format, audioData, 0, audioData.length);
            clip.addLineListener(event -> {
                if (event.getType() == LineEvent.Type.STOP && clip.isOpen()) {
                    clip.close();
                }
            });
            clip.start();
        } catch (Exception ex) {
            // Sound is optional.
        }
    }

    private void generateObstacles() {
        obstacles.clear();
        int targetCount = Math.min(difficulty.obstacleCount, Math.max(0, getColumns() * getRows() / 9));
        int attempts = 0;
        while (obstacles.size() < targetCount && attempts < targetCount * 40 + 100) {
            attempts++;
            int x = random.nextInt(getColumns());
            int y = random.nextInt(getRows());
            if (isOccupied(x, y) || isNearSpawn(x, y)) {
                continue;
            }
            obstacles.add(new Tile(x, y));
        }
    }

    private boolean isNearSpawn(int x, int y) {
        int spawnX = Math.max(4, getColumns() / 2);
        int spawnY = Math.max(4, getRows() / 2);
        return Math.abs(x - spawnX) <= 1 && Math.abs(y - spawnY) <= 1;
    }

    private void placeFood() {
        for (int attempts = 0; attempts < 500; attempts++) {
            int x = random.nextInt(Math.max(1, getColumns()));
            int y = random.nextInt(Math.max(1, getRows()));
            if (!isOccupied(x, y)) {
                food = new Tile(x, y);
                return;
            }
        }

        food = new Tile(0, 0);
    }

    private void spawnPowerUp() {
        if (powerUp != null) {
            return;
        }

        for (int attempts = 0; attempts < 400; attempts++) {
            int x = random.nextInt(Math.max(1, getColumns()));
            int y = random.nextInt(Math.max(1, getRows()));
            if (isOccupied(x, y) || (food != null && food.x == x && food.y == y)) {
                continue;
            }

            PowerUpType type = PowerUpType.values()[random.nextInt(PowerUpType.values().length)];
            powerUp = new PowerUp(x, y, type);
            return;
        }
    }

    private boolean isOccupied(int x, int y) {
        if (snakeHead != null && snakeHead.x == x && snakeHead.y == y) {
            return true;
        }
        if (food != null && food.x == x && food.y == y) {
            return true;
        }
        if (powerUp != null && powerUp.x == x && powerUp.y == y) {
            return true;
        }
        for (Tile part : snakeBody) {
            if (part.x == x && part.y == y) {
                return true;
            }
        }
        for (Tile obstacle : obstacles) {
            if (obstacle.x == x && obstacle.y == y) {
                return true;
            }
        }
        return false;
    }

    private int getColumns() {
        return Math.max(1, boardWidth / TILE_SIZE);
    }

    private int getRows() {
        return Math.max(1, boardHeight / TILE_SIZE);
    }

    private double getCurrentMoveDelayMs() {
        double delay = difficulty.delayMs;
        if (System.currentTimeMillis() < speedBoostUntilMs) {
            delay *= 0.72;
        }
        return Math.max(42.0, delay);
    }

    private void burstParticles(double x, double y, Color color, int count) {
        for (int i = 0; i < count && particles.size() < MAX_PARTICLES; i++) {
            double angle = random.nextDouble() * Math.PI * 2.0;
            double speed = 60.0 + random.nextDouble() * 160.0;
            double vx = Math.cos(angle) * speed;
            double vy = Math.sin(angle) * speed;
            float size = 3.0f + random.nextFloat() * 4.5f;
            float life = 0.35f + random.nextFloat() * 0.6f;
            particles.add(new Particle(x, y, vx, vy, life, size, color));
        }
    }

    private void updateParticles(double deltaMs) {
        for (int i = particles.size() - 1; i >= 0; i--) {
            if (!particles.get(i).update(deltaMs)) {
                particles.remove(i);
            }
        }
    }

    @Override
    public void actionPerformed(ActionEvent e) {
        syncBoardSize();

        long nowNs = System.nanoTime();
        double deltaMs = (nowNs - lastFrameNs) / 1_000_000.0;
        if (deltaMs > 80.0) {
            deltaMs = 80.0;
        }
        lastFrameNs = nowNs;

        if (state == GameState.PLAYING) {
            accumulatorMs += deltaMs;
            double delayMs = getCurrentMoveDelayMs();
            while (accumulatorMs >= delayMs && state == GameState.PLAYING) {
                previousSnakeHead = new Tile(snakeHead.x, snakeHead.y);
                previousSnakeBody.clear();
                for (Tile part : snakeBody) {
                    previousSnakeBody.add(new Tile(part.x, part.y));
                }
                performGameStep();
                accumulatorMs -= delayMs;
                delayMs = getCurrentMoveDelayMs();
            }
            animationProgress = Math.min(1.0, accumulatorMs / getCurrentMoveDelayMs());
        } else {
            animationProgress = 1.0;
        }

        updateParticles(deltaMs);
        layoutButtons();
        updateButtonState();
        repaint();
    }

    private void performGameStep() {
        long nowMs = System.currentTimeMillis();

        directionX = requestedDirectionX;
        directionY = requestedDirectionY;

        Tile currentHead = new Tile(snakeHead.x, snakeHead.y);
        Tile nextHead = new Tile(currentHead.x + directionX, currentHead.y + directionY);

        boolean ateFood = food != null && nextHead.x == food.x && nextHead.y == food.y;
        boolean atePowerUp = powerUp != null && nextHead.x == powerUp.x && nextHead.y == powerUp.y;

        if (ateFood) {
            playEatSound();
            burstParticles((food.x + 0.5) * TILE_SIZE, (food.y + 0.5) * TILE_SIZE, new Color(255, 120, 90), 18);
        }

        if (atePowerUp) {
            playPowerUpSound();
            burstParticles((powerUp.x + 0.5) * TILE_SIZE, (powerUp.y + 0.5) * TILE_SIZE, powerUpColor(powerUp.type), 24);
        }

        boolean hitsWall = nextHead.x < 0 || nextHead.x >= getColumns() || nextHead.y < 0 || nextHead.y >= getRows();
        boolean hitsObstacle = false;
        for (Tile obstacle : obstacles) {
            if (obstacle.x == nextHead.x && obstacle.y == nextHead.y) {
                hitsObstacle = true;
                break;
            }
        }

        int bodyCollisionLimit = snakeBody.size();
        if (!ateFood && bodyCollisionLimit > 0) {
            bodyCollisionLimit -= 1;
        }

        boolean hitsBody = false;
        for (int i = 0; i < bodyCollisionLimit; i++) {
            Tile part = snakeBody.get(i);
            if (part.x == nextHead.x && part.y == nextHead.y) {
                hitsBody = true;
                break;
            }
        }

        if ((hitsWall || hitsObstacle || hitsBody) && shieldCharges > 0) {
            shieldCharges--;
            burstParticles((nextHead.x + 0.5) * TILE_SIZE, (nextHead.y + 0.5) * TILE_SIZE, new Color(120, 220, 255), 26);
            nextHead = currentHead;
            ateFood = false;
            atePowerUp = false;
        } else if (hitsWall || hitsObstacle || hitsBody) {
            gameOverStartedAtMs = nowMs;
            state = GameState.GAME_OVER;
            if (!roundSaved) {
                recordScore();
                roundSaved = true;
            }
            playGameOverSound();
            burstParticles((currentHead.x + 0.5) * TILE_SIZE, (currentHead.y + 0.5) * TILE_SIZE, new Color(255, 92, 92), 42);
            updateButtonState();
            return;
        }

        previousSnakeHead = currentHead;
        snakeHead = nextHead;

        List<Tile> oldBody = new ArrayList<>(snakeBody);
        List<Tile> nextBody = new ArrayList<>();
        if (!oldBody.isEmpty()) {
            nextBody.add(new Tile(currentHead.x, currentHead.y));
            for (int i = 0; i < oldBody.size() - 1; i++) {
                Tile previous = oldBody.get(i);
                nextBody.add(new Tile(previous.x, previous.y));
            }
        }

        if (ateFood) {
            if (oldBody.isEmpty()) {
                nextBody.add(new Tile(currentHead.x, currentHead.y));
            } else {
                Tile tail = oldBody.get(oldBody.size() - 1);
                nextBody.add(new Tile(tail.x, tail.y));
            }
            score += 1;
            highScore = Math.max(highScore, score);
            placeFood();
            if (random.nextDouble() < difficulty.powerUpChance) {
                spawnPowerUp();
            }
        }

        if (atePowerUp && powerUp != null) {
            if (powerUp.type == PowerUpType.SPEED) {
                speedBoostUntilMs = nowMs + 6500L;
            } else if (powerUp.type == PowerUpType.SHIELD) {
                shieldCharges++;
            } else if (powerUp.type == PowerUpType.BONUS) {
                score += 3;
                highScore = Math.max(highScore, score);
            }
            powerUp = null;
        }

        if (powerUp == null && random.nextDouble() < difficulty.powerUpChance * 0.45) {
            spawnPowerUp();
        }

        snakeBody.clear();
        snakeBody.addAll(nextBody);
    }

    private Color powerUpColor(PowerUpType type) {
        if (type == PowerUpType.SPEED) {
            return new Color(92, 225, 255);
        }
        if (type == PowerUpType.SHIELD) {
            return new Color(140, 255, 180);
        }
        return new Color(255, 214, 92);
    }

    private void syncBoardSize() {
        int currentWidth = Math.max(1, getWidth());
        int currentHeight = Math.max(1, getHeight());
        if (currentWidth != boardWidth || currentHeight != boardHeight) {
            boardWidth = currentWidth;
            boardHeight = currentHeight;
            layoutButtons();
        }
    }

    private void toggleFullscreen() {
        if (frame == null) {
            return;
        }

        fullscreen = !fullscreen;
        if (fullscreen) {
            windowedWidth = boardWidth;
            windowedHeight = boardHeight;
            Dimension screen = Toolkit.getDefaultToolkit().getScreenSize();
            boardWidth = screen.width;
            boardHeight = screen.height;
        } else {
            boardWidth = windowedWidth;
            boardHeight = windowedHeight;
        }

        setPreferredSize(new Dimension(boardWidth, boardHeight));
        frame.dispose();
        frame.setUndecorated(fullscreen);
        frame.setResizable(false);
        frame.setContentPane(this);
        frame.pack();
        if (fullscreen) {
            frame.setLocation(0, 0);
        } else {
            frame.setLocationRelativeTo(null);
        }
        frame.setVisible(true);
        layoutButtons();
        updateButtonState();
        requestFocusInWindow();
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        syncBoardSize();
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        drawBackground(g2);
        drawGrid(g2);
        drawObstacles(g2);
        drawFood(g2);
        drawPowerUp(g2);
        drawSnake(g2);
        drawParticles(g2);
        drawHud(g2);
        drawStateOverlay(g2);

        g2.dispose();
    }

    private void drawBackground(Graphics2D g2) {
        g2.setPaint(new GradientPaint(0, 0, new Color(7, 12, 24), 0, boardHeight, new Color(3, 6, 16)));
        g2.fillRect(0, 0, boardWidth, boardHeight);

        g2.setColor(new Color(48, 255, 220, 18));
        g2.fillOval(boardWidth - 220, -80, 280, 280);
        g2.setColor(new Color(98, 125, 255, 22));
        g2.fillOval(-120, boardHeight - 260, 320, 320);
    }

    private void drawGrid(Graphics2D g2) {
        g2.setColor(new Color(110, 180, 255, 24));
        for (int x = 0; x <= getColumns(); x++) {
            int px = x * TILE_SIZE;
            g2.drawLine(px, 0, px, boardHeight);
        }
        for (int y = 0; y <= getRows(); y++) {
            int py = y * TILE_SIZE;
            g2.drawLine(0, py, boardWidth, py);
        }
    }

    private void drawObstacles(Graphics2D g2) {
        for (Tile obstacle : obstacles) {
            int px = obstacle.x * TILE_SIZE;
            int py = obstacle.y * TILE_SIZE;
            g2.setColor(new Color(38, 54, 86, 220));
            g2.fill(new RoundRectangle2D.Double(px + 2, py + 2, TILE_SIZE - 4, TILE_SIZE - 4, 10, 10));
            g2.setColor(new Color(92, 171, 255, 80));
            g2.draw(new RoundRectangle2D.Double(px + 2, py + 2, TILE_SIZE - 4, TILE_SIZE - 4, 10, 10));
        }
    }

    private void drawFood(Graphics2D g2) {
        if (food == null) {
            return;
        }

        double pulse = 0.86 + 0.12 * Math.sin(System.currentTimeMillis() / 120.0);
        int size = (int) (TILE_SIZE * pulse);
        int x = food.x * TILE_SIZE + (TILE_SIZE - size) / 2;
        int y = food.y * TILE_SIZE + (TILE_SIZE - size) / 2;

        g2.setColor(new Color(255, 68, 95, 90));
        g2.fillOval(x - 4, y - 4, size + 8, size + 8);
        g2.setColor(new Color(255, 77, 96));
        g2.fillOval(x, y, size, size);
        g2.setColor(new Color(255, 224, 214));
        g2.fillOval(x + size / 3, y + size / 4, size / 6, size / 6);
        g2.setColor(new Color(64, 183, 92));
        g2.fillOval(x + size / 2 - 2, y - 4, Math.max(4, size / 5), Math.max(4, size / 3));
        g2.setColor(new Color(30, 122, 46));
        g2.drawLine(x + size / 2, y + 2, x + size / 2 + 4, y - 6);
    }

    private void drawPowerUp(Graphics2D g2) {
        if (powerUp == null) {
            return;
        }

        Color base = powerUpColor(powerUp.type);
        int px = powerUp.x * TILE_SIZE;
        int py = powerUp.y * TILE_SIZE;
        double pulse = 0.72 + 0.18 * Math.sin(System.currentTimeMillis() / 95.0);
        int size = (int) (TILE_SIZE * pulse);
        int offset = (TILE_SIZE - size) / 2;

        g2.setColor(new Color(base.getRed(), base.getGreen(), base.getBlue(), 80));
        g2.fillOval(px - 5, py - 5, TILE_SIZE + 10, TILE_SIZE + 10);
        g2.setColor(base);
        g2.fillOval(px + offset, py + offset, size, size);

        g2.setColor(Color.BLACK);
        g2.setFont(new Font("Segoe UI", Font.BOLD, 14));
        String symbol = powerUp.type == PowerUpType.SPEED ? "S" : powerUp.type == PowerUpType.SHIELD ? "\u25C6" : "+";
        FontMetrics metrics = g2.getFontMetrics();
        int sx = px + (TILE_SIZE - metrics.stringWidth(symbol)) / 2;
        int sy = py + (TILE_SIZE + metrics.getAscent()) / 2 - 2;
        g2.drawString(symbol, sx, sy);
    }

    private void drawSnake(Graphics2D g2) {
        if (snakeHead == null) {
            return;
        }

        double progress = Math.max(0.0, Math.min(1.0, animationProgress));
        drawSnakeSegment(g2, previousSnakeHead, snakeHead, progress, true);

        for (int i = 0; i < snakeBody.size(); i++) {
            Tile previous = i < previousSnakeBody.size() ? previousSnakeBody.get(i) : snakeBody.get(i);
            drawSnakeSegment(g2, previous, snakeBody.get(i), progress, false);
        }
    }

    private void drawSnakeSegment(Graphics2D g2, Tile previous, Tile current, double progress, boolean head) {
        if (current == null) {
            return;
        }

        Tile from = previous != null ? previous : current;
        double x = lerp(from.x, current.x, progress);
        double y = lerp(from.y, current.y, progress);
        int px = (int) Math.round(x * TILE_SIZE);
        int py = (int) Math.round(y * TILE_SIZE);

        Color fill = head ? new Color(148, 255, 173) : new Color(30, 219, 140);
        Color glow = head ? new Color(150, 255, 186, 120) : new Color(70, 255, 190, 80);
        g2.setColor(glow);
        g2.fill(new Ellipse2D.Double(px - 4, py - 4, TILE_SIZE + 8, TILE_SIZE + 8));
        g2.setColor(fill);
        g2.fill(new RoundRectangle2D.Double(px + 2, py + 2, TILE_SIZE - 4, TILE_SIZE - 4, 12, 12));
        g2.setColor(new Color(16, 34, 16, 110));
        g2.draw(new RoundRectangle2D.Double(px + 2, py + 2, TILE_SIZE - 4, TILE_SIZE - 4, 12, 12));

        if (head) {
            drawSnakeEyes(g2, px, py);
        }
    }

    private void drawSnakeEyes(Graphics2D g2, int px, int py) {
        g2.setColor(new Color(8, 20, 12));
        int eyeSize = 4;
        int leftEyeX = px + 7;
        int rightEyeX = px + TILE_SIZE - 11;
        int eyeY = py + 7;

        if (directionX == -1) {
            leftEyeX = px + 5;
            rightEyeX = px + 5;
        } else if (directionX == 1) {
            leftEyeX = px + TILE_SIZE - 9;
            rightEyeX = px + TILE_SIZE - 9;
        }

        if (directionY == -1) {
            eyeY = py + 5;
        } else if (directionY == 1) {
            eyeY = py + TILE_SIZE - 9;
        }

        g2.fillOval(leftEyeX, eyeY, eyeSize, eyeSize);
        g2.fillOval(rightEyeX, eyeY, eyeSize, eyeSize);
    }

    private void drawParticles(Graphics2D g2) {
        for (Particle particle : particles) {
            float alpha = Math.max(0f, particle.life / particle.maxLife);
            g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha));
            g2.setColor(particle.color);
            double size = particle.size + (1.0 - alpha) * 2.0;
            g2.fill(new Ellipse2D.Double(particle.x - size / 2.0, particle.y - size / 2.0, size, size));
        }
        g2.setComposite(AlphaComposite.SrcOver);
    }

    private void drawHud(Graphics2D g2) {
        g2.setFont(new Font("Segoe UI", Font.BOLD, 18));
        g2.setColor(new Color(0, 0, 0, 130));
        g2.fillRoundRect(14, boardHeight - 66, Math.min(boardWidth - 28, 500), 50, 20, 20);
        g2.setColor(new Color(90, 255, 218, 180));
        g2.drawRoundRect(14, boardHeight - 66, Math.min(boardWidth - 28, 500), 50, 20, 20);

        g2.setColor(Color.WHITE);
        g2.drawString("Score: " + score, 28, boardHeight - 35);
        g2.drawString("High Score: " + highScore, 150, boardHeight - 35);
        g2.drawString("Difficulty: " + difficulty.name(), 320, boardHeight - 35);

        if (shieldCharges > 0) {
            g2.setColor(new Color(130, 245, 255));
            g2.drawString("Shield x" + shieldCharges, 28, boardHeight - 14);
        } else if (System.currentTimeMillis() < speedBoostUntilMs) {
            g2.setColor(new Color(255, 220, 110));
            g2.drawString("Speed Boost", 28, boardHeight - 14);
        } else {
            g2.setColor(new Color(190, 200, 225));
            g2.drawString("P Pause | R Restart | ESC Menu | F11 Fullscreen", 28, boardHeight - 14);
        }
    }

    private void drawStateOverlay(Graphics2D g2) {
        if (state == GameState.PLAYING) {
            return;
        }

        int panelWidth = Math.min(boardWidth - 80, 620);
        int panelHeight = state == GameState.LEADERBOARD ? 380 : state == GameState.SETTINGS ? 340 : 300;
        int panelX = (boardWidth - panelWidth) / 2;
        int panelY = (boardHeight - panelHeight) / 2 - 10;

        g2.setColor(new Color(0, 0, 0, 150));
        g2.fillRect(0, 0, boardWidth, boardHeight);

        g2.setColor(new Color(8, 16, 30, 235));
        g2.fillRoundRect(panelX, panelY, panelWidth, panelHeight, 28, 28);
        g2.setColor(new Color(88, 255, 215, 170));
        g2.setStroke(new BasicStroke(2f));
        g2.drawRoundRect(panelX, panelY, panelWidth, panelHeight, 28, 28);

        if (state == GameState.MENU) {
            drawTitle(g2, "NEON SNAKE", boardWidth / 2, panelY + 58, 52, new Color(180, 255, 220));
            drawSubtitle(g2, "Arcade snake with audio, power-ups, and leaderboard saves", boardWidth / 2, panelY + 92);
            drawBulletList(g2, panelX + 56, panelY + 136, new String[] {
                    "Smooth motion and particle effects",
                    "Sound effects and looping background music",
                    "Obstacles, power-ups, and high-score saving",
                    "Pause, restart, settings, and fullscreen"
            });
        } else if (state == GameState.SETTINGS) {
            drawTitle(g2, "SETTINGS", boardWidth / 2, panelY + 56, 44, new Color(160, 245, 255));
            drawSubtitle(g2, "Difficulty, audio, and display options", boardWidth / 2, panelY + 88);
            drawBulletList(g2, panelX + 56, panelY + 132, new String[] {
                    "Choose a difficulty for speed and obstacle density",
                    "Toggle music and sound effects",
                    "Use fullscreen for an immersive board"
            });
        } else if (state == GameState.LEADERBOARD) {
            drawTitle(g2, "LEADERBOARD", boardWidth / 2, panelY + 56, 44, new Color(255, 225, 128));
            drawSubtitle(g2, "Top local scores saved on this machine", boardWidth / 2, panelY + 88);
            drawLeaderboardEntries(g2, panelX + 58, panelY + 128);
        } else if (state == GameState.PAUSED) {
            drawTitle(g2, "PAUSED", boardWidth / 2, panelY + 80, 48, new Color(255, 238, 140));
            drawSubtitle(g2, "Press P or Resume to continue", boardWidth / 2, panelY + 126);
        } else if (state == GameState.GAME_OVER) {
            double beat = 1.0 + 0.07 * Math.sin((System.currentTimeMillis() - gameOverStartedAtMs) / 110.0);
            drawTitle(g2, "GAME OVER", boardWidth / 2, panelY + 78, (int) (48 * beat), new Color(255, 112, 112));
            drawSubtitle(g2, "Final score: " + score + "  |  High score: " + highScore, boardWidth / 2, panelY + 128);
            drawSubtitle(g2, "Restart to try again or go back to the main menu", boardWidth / 2, panelY + 156);
        }
    }

    private void drawLeaderboardEntries(Graphics2D g2, int startX, int startY) {
        g2.setFont(new Font("Segoe UI", Font.BOLD, 18));
        if (leaderboard.isEmpty()) {
            g2.setColor(new Color(220, 230, 250));
            g2.drawString("No scores yet. Play a round to create the first entry.", startX, startY + 30);
            return;
        }

        SimpleDateFormat formatter = new SimpleDateFormat("MMM d, HH:mm", Locale.getDefault());
        int y = startY;
        for (int i = 0; i < Math.min(leaderboard.size(), 6); i++) {
            ScoreEntry entry = leaderboard.get(i);
            g2.setColor(i == 0 ? new Color(255, 224, 128) : new Color(225, 235, 255));
            g2.drawString((i + 1) + ". " + entry.name + " - " + entry.score, startX, y);
            g2.setFont(new Font("Segoe UI", Font.PLAIN, 14));
            g2.setColor(new Color(160, 180, 210));
            g2.drawString(formatter.format(new Date(entry.timestamp)), startX + 300, y);
            g2.setFont(new Font("Segoe UI", Font.BOLD, 18));
            y += 42;
        }
    }

    private void drawTitle(Graphics2D g2, String text, int centerX, int baselineY, int size, Color color) {
        g2.setFont(new Font("Segoe UI Black", Font.BOLD, size));
        g2.setColor(new Color(0, 0, 0, 120));
        FontMetrics metrics = g2.getFontMetrics();
        int x = centerX - metrics.stringWidth(text) / 2;
        g2.drawString(text, x + 3, baselineY + 3);
        g2.setColor(color);
        g2.drawString(text, x, baselineY);
    }

    private void drawSubtitle(Graphics2D g2, String text, int centerX, int baselineY) {
        g2.setFont(new Font("Segoe UI", Font.PLAIN, 16));
        g2.setColor(new Color(220, 230, 245));
        FontMetrics metrics = g2.getFontMetrics();
        g2.drawString(text, centerX - metrics.stringWidth(text) / 2, baselineY);
    }

    private void drawBulletList(Graphics2D g2, int x, int y, String[] items) {
        g2.setFont(new Font("Segoe UI", Font.PLAIN, 17));
        int currentY = y;
        for (String item : items) {
            g2.setColor(new Color(110, 255, 214));
            g2.fillOval(x, currentY - 12, 8, 8);
            g2.setColor(new Color(230, 235, 248));
            g2.drawString(item, x + 18, currentY - 4);
            currentY += 36;
        }
    }

    private double lerp(double from, double to, double progress) {
        return from + (to - from) * progress;
    }

    @Override
    public void keyPressed(KeyEvent e) {
        int keyCode = e.getKeyCode();
        if (keyCode == KeyEvent.VK_F11) {
            toggleFullscreen();
            return;
        }

        if (keyCode == KeyEvent.VK_ESCAPE) {
            openMenu();
            return;
        }

        if (keyCode == KeyEvent.VK_P) {
            togglePause();
            return;
        }

        if (keyCode == KeyEvent.VK_R) {
            startGame();
            return;
        }

        if (state != GameState.PLAYING) {
            if (keyCode == KeyEvent.VK_ENTER && state == GameState.MENU) {
                startGame();
            }
            return;
        }

        if ((keyCode == KeyEvent.VK_UP || keyCode == KeyEvent.VK_W) && directionY != 1) {
            requestedDirectionX = 0;
            requestedDirectionY = -1;
        } else if ((keyCode == KeyEvent.VK_DOWN || keyCode == KeyEvent.VK_S) && directionY != -1) {
            requestedDirectionX = 0;
            requestedDirectionY = 1;
        } else if ((keyCode == KeyEvent.VK_LEFT || keyCode == KeyEvent.VK_A) && directionX != 1) {
            requestedDirectionX = -1;
            requestedDirectionY = 0;
        } else if ((keyCode == KeyEvent.VK_RIGHT || keyCode == KeyEvent.VK_D) && directionX != -1) {
            requestedDirectionX = 1;
            requestedDirectionY = 0;
        }
    }

    @Override
    public void keyTyped(KeyEvent e) {
    }

    @Override
    public void keyReleased(KeyEvent e) {
    }
}