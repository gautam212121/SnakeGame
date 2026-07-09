// UI State & Screens Management
const Screens = {
    MENU: 'screen-menu',
    SETTINGS: 'screen-settings',
    LEADERBOARD: 'screen-leaderboard',
    PLAYING: 'screen-playing'
};

let activeScreen = Screens.MENU;
let isPaused = false;
let isGameOver = false;

// Audio Configuration
let audioCtx = null;
let musicEnabled = true;
let sfxEnabled = true;
let musicTimerId = null;
let currentNoteIndex = 0;
let nextNoteTime = 0;

const melody = [
    392.00, 0, 523.25, 0, 659.25, 0, 523.25, 0,
    440.00, 0, 587.33, 0, 698.46, 0, 587.33, 0,
    392.00, 0, 493.88, 0, 587.33, 0, 493.88, 0,
    349.23, 0, 440.00, 0, 523.25, 0, 440.00, 0
];
const noteDurations = [
    180, 70, 180, 70, 210, 80, 180, 120,
    180, 70, 180, 70, 210, 80, 180, 120,
    180, 70, 180, 70, 210, 80, 180, 120,
    180, 70, 180, 70, 210, 80, 180, 180
];

// Difficulty Definitions
const Difficulty = {
    EASY: { delayMs: 135, obstacleCount: 5, powerUpChance: 0.045 },
    NORMAL: { delayMs: 100, obstacleCount: 9, powerUpChance: 0.060 },
    HARD: { delayMs: 72, obstacleCount: 14, powerUpChance: 0.082 }
};
let activeDifficulty = 'NORMAL';

// Game Engine State
const TILE_SIZE = 25;
const COLS = 28; // 700 / 25
const ROWS = 28; // 700 / 25
const MAX_PARTICLES = 240;

const canvas = document.getElementById('game-canvas');
const ctx = canvas.getContext('2d');

let snakeHead = { x: 14, y: 14 };
let previousSnakeHead = { x: 14, y: 14 };
let snakeBody = [];
let previousSnakeBody = [];
let obstacles = [];
let particles = [];
let food = null;
let powerUp = null;

let score = 0;
let highScore = 0;
let shieldCharges = 0;
let speedBoostUntilMs = 0;
let directionX = 1;
let directionY = 0;
let requestedDirectionX = 1;
let requestedDirectionY = 0;

let lastFrameTime = 0;
let accumulatorMs = 0;
let animationProgress = 1.0;
let gameOverStartedAtMs = 0;

// Leaderboard Database
let leaderboard = [];

// Init Web Audio
function initAudio() {
    if (!audioCtx) {
        audioCtx = new (window.AudioContext || window.webkitAudioContext)();
    }
    if (audioCtx.state === 'suspended') {
        audioCtx.resume();
    }
}

// Synthesize Tones
function playToneSequence(frequencies, durations, volume) {
    if (!sfxEnabled) return;
    initAudio();
    let time = audioCtx.currentTime;
    frequencies.forEach((freq, i) => {
        if (freq > 0) {
            const osc = audioCtx.createOscillator();
            const gain = audioCtx.createGain();
            osc.connect(gain);
            gain.connect(audioCtx.destination);
            
            osc.frequency.setValueAtTime(freq, time);
            osc.type = 'triangle';
            
            const durationSec = durations[i] / 1000;
            gain.gain.setValueAtTime(0, time);
            gain.gain.linearRampToValueAtTime(volume, time + 0.005);
            gain.gain.setValueAtTime(volume, time + durationSec - 0.01);
            gain.gain.linearRampToValueAtTime(0, time + durationSec);
            
            osc.start(time);
            osc.stop(time + durationSec);
        }
        time += durations[i] / 1000;
    });
}

// Background Music Loop
function startMusic() {
    if (!musicEnabled) return;
    initAudio();
    if (musicTimerId) return;
    
    currentNoteIndex = 0;
    nextNoteTime = audioCtx.currentTime;
    scheduler();
}

function scheduler() {
    while (nextNoteTime < audioCtx.currentTime + 0.1) {
        scheduleNote(currentNoteIndex, nextNoteTime);
        nextNoteTime += noteDurations[currentNoteIndex] / 1000;
        currentNoteIndex = (currentNoteIndex + 1) % melody.length;
    }
    musicTimerId = setTimeout(scheduler, 25);
}

function scheduleNote(index, time) {
    const freq = melody[index];
    const duration = noteDurations[index] / 1000;
    if (freq <= 0) return;
    
    const osc = audioCtx.createOscillator();
    const gain = audioCtx.createGain();
    osc.connect(gain);
    gain.connect(audioCtx.destination);
    
    osc.frequency.setValueAtTime(freq, time);
    osc.type = 'sine';
    
    gain.gain.setValueAtTime(0, time);
    gain.gain.linearRampToValueAtTime(0.04, time + 0.01);
    gain.gain.setValueAtTime(0.04, time + duration - 0.02);
    gain.gain.linearRampToValueAtTime(0, time + duration);
    
    osc.start(time);
    osc.stop(time + duration);
}

function stopMusic() {
    if (musicTimerId) {
        clearTimeout(musicTimerId);
        musicTimerId = null;
    }
}

// Navigation Screens
function showScreen(screen) {
    activeScreen = screen;
    document.querySelectorAll('.game-screen').forEach(el => {
        el.classList.remove('active');
    });
    document.getElementById(screen).classList.add('active');

    // UI audio feedback
    if (screen !== Screens.PLAYING) {
        stopMusic();
    }
}

// Game Setup & Reset
function resetRound(playing) {
    score = 0;
    shieldCharges = 0;
    speedBoostUntilMs = 0;
    accumulatorMs = 0;
    animationProgress = 1.0;
    directionX = 1;
    directionY = 0;
    requestedDirectionX = 1;
    requestedDirectionY = 0;
    particles = [];
    obstacles = [];
    powerUp = null;
    
    snakeHead = { x: Math.max(4, Math.floor(COLS / 2)), y: Math.max(4, Math.floor(ROWS / 2)) };
    previousSnakeHead = { ...snakeHead };
    snakeBody = [];
    previousSnakeBody = [];

    generateObstacles();
    placeFood();
    if (Math.random() < 0.35) {
        spawnPowerUp();
    }

    if (!playing) {
        gameOverStartedAtMs = 0;
    }
    
    updateHUD();
}

function startGame() {
    initAudio();
    resetRound(true);
    isPaused = false;
    isGameOver = false;
    
    document.getElementById('overlay-paused').classList.add('hidden');
    document.getElementById('overlay-gameover').classList.add('hidden');
    
    showScreen(Screens.PLAYING);
    startMusic();
    
    lastFrameTime = performance.now();
    requestAnimationFrame(gameLoop);
}

function togglePause() {
    if (isGameOver) return;
    isPaused = !isPaused;
    playToneSequence([880, 1174], [35, 45], 0.05);

    const pauseOverlay = document.getElementById('overlay-paused');
    const pauseBtn = document.getElementById('btn-pause-toggle');
    
    if (isPaused) {
        pauseOverlay.classList.remove('hidden');
        pauseBtn.innerText = 'RESUME';
        stopMusic();
    } else {
        pauseOverlay.classList.add('hidden');
        pauseBtn.innerText = 'PAUSE';
        startMusic();
        lastFrameTime = performance.now();
        requestAnimationFrame(gameLoop);
    }
}

// Obstacle & Food Spawning
function generateObstacles() {
    const limit = Difficulty[activeDifficulty].obstacleCount;
    let attempts = 0;
    while (obstacles.length < limit && attempts < 500) {
        attempts++;
        const x = Math.floor(Math.random() * COLS);
        const y = Math.floor(Math.random() * ROWS);
        if (isOccupied(x, y) || isNearSpawn(x, y)) continue;
        obstacles.push({ x, y });
    }
}

function isNearSpawn(x, y) {
    const spawnX = Math.max(4, Math.floor(COLS / 2));
    const spawnY = Math.max(4, Math.floor(ROWS / 2));
    return Math.abs(x - spawnX) <= 1 && Math.abs(y - spawnY) <= 1;
}

function placeFood() {
    for (let attempts = 0; attempts < 500; attempts++) {
        const x = Math.floor(Math.random() * COLS);
        const y = Math.floor(Math.random() * ROWS);
        if (!isOccupied(x, y)) {
            food = { x, y };
            return;
        }
    }
    food = { x: 0, y: 0 };
}

function spawnPowerUp() {
    if (powerUp) return;
    for (let attempts = 0; attempts < 400; attempts++) {
        const x = Math.floor(Math.random() * COLS);
        const y = Math.floor(Math.random() * ROWS);
        if (isOccupied(x, y) || (food && food.x === x && food.y === y)) continue;

        const types = ['SPEED', 'SHIELD', 'BONUS'];
        const type = types[Math.floor(Math.random() * types.length)];
        powerUp = { x, y, type };
        return;
    }
}

function isOccupied(x, y) {
    if (snakeHead.x === x && snakeHead.y === y) return true;
    if (food && food.x === x && food.y === y) return true;
    if (powerUp && powerUp.x === x && powerUp.y === y) return true;
    for (const part of snakeBody) {
        if (part.x === x && part.y === y) return true;
    }
    for (const obs of obstacles) {
        if (obs.x === x && obs.y === y) return true;
    }
    return false;
}

function getCurrentMoveDelay() {
    let delay = Difficulty[activeDifficulty].delayMs;
    if (Date.now() < speedBoostUntilMs) {
        delay *= 0.72;
    }
    return Math.max(42, delay);
}

// Particle System
function burstParticles(x, y, color, count) {
    for (let i = 0; i < count && particles.length < MAX_PARTICLES; i++) {
        const angle = Math.random() * Math.PI * 2;
        const speed = 60 + Math.random() * 160;
        const vx = Math.cos(angle) * speed;
        const vy = Math.sin(angle) * speed;
        const size = 3 + Math.random() * 4.5;
        const life = 0.35 + Math.random() * 0.6;
        particles.push({
            x, y, vx, vy, life, maxLife: life, size, color
        });
    }
}

function updateParticles(deltaSeconds) {
    for (let i = particles.length - 1; i >= 0; i--) {
        const p = particles[i];
        p.x += p.vx * deltaSeconds;
        p.y += p.vy * deltaSeconds;
        p.life -= deltaSeconds;
        if (p.life <= 0) {
            particles.splice(i, 1);
        }
    }
}

// Core Game Loop
function gameLoop(now) {
    if (activeScreen !== Screens.PLAYING || isPaused || isGameOver) return;

    const deltaMs = Math.min(80, now - lastFrameTime);
    lastFrameTime = now;

    accumulatorMs += deltaMs;
    let delay = getCurrentMoveDelay();

    while (accumulatorMs >= delay) {
        previousSnakeHead = { ...snakeHead };
        previousSnakeBody = snakeBody.map(b => ({ ...b }));
        performGameStep();
        accumulatorMs -= delay;
        delay = getCurrentMoveDelay();
    }

    animationProgress = Math.min(1.0, accumulatorMs / delay);
    
    updateParticles(deltaMs / 1000);
    drawGame();
    
    requestAnimationFrame(gameLoop);
}

function performGameStep() {
    directionX = requestedDirectionX;
    directionY = requestedDirectionY;

    const nextHead = { x: snakeHead.x + directionX, y: snakeHead.y + directionY };
    
    const ateFood = food && nextHead.x === food.x && nextHead.y === food.y;
    const atePowerUp = powerUp && nextHead.x === powerUp.x && nextHead.y === powerUp.y;

    if (ateFood) {
        playToneSequence([523.25, 659.25, 783.99], [45, 45, 65], 0.08);
        burstParticles((food.x + 0.5) * TILE_SIZE, (food.y + 0.5) * TILE_SIZE, '#ff785a', 18);
    }

    if (atePowerUp) {
        playToneSequence([880, 988, 1174], [55, 55, 85], 0.08);
        burstParticles((powerUp.x + 0.5) * TILE_SIZE, (powerUp.y + 0.5) * TILE_SIZE, getPowerUpColor(powerUp.type), 24);
    }

    // Collisions
    const hitsWall = nextHead.x < 0 || nextHead.x >= COLS || nextHead.y < 0 || nextHead.y >= ROWS;
    let hitsObstacle = false;
    for (const obs of obstacles) {
        if (obs.x === nextHead.x && obs.y === nextHead.y) {
            hitsObstacle = true;
            break;
        }
    }

    let hitsBody = false;
    const bodyCollisionLimit = ateFood ? snakeBody.length : Math.max(0, snakeBody.length - 1);
    for (let i = 0; i < bodyCollisionLimit; i++) {
        if (snakeBody[i].x === nextHead.x && snakeBody[i].y === nextHead.y) {
            hitsBody = true;
            break;
        }
    }

    if ((hitsWall || hitsObstacle || hitsBody) && shieldCharges > 0) {
        shieldCharges--;
        burstParticles((nextHead.x + 0.5) * TILE_SIZE, (nextHead.y + 0.5) * TILE_SIZE, '#78dcff', 26);
        updateHUD();
        // Do not move forward, shield bounces back
        return;
    } else if (hitsWall || hitsObstacle || hitsBody) {
        // Game Over
        isGameOver = true;
        gameOverStartedAtMs = Date.now();
        playToneSequence([392.0, 311.13, 261.63], [120, 140, 180], 0.10);
        burstParticles((snakeHead.x + 0.5) * TILE_SIZE, (snakeHead.y + 0.5) * TILE_SIZE, '#ff5c5c', 42);
        
        saveScore();
        document.getElementById('gameover-score').innerText = score;
        document.getElementById('overlay-gameover').classList.remove('hidden');
        stopMusic();
        return;
    }

    // Move body
    const nextBody = [];
    if (snakeBody.length > 0) {
        nextBody.push({ ...snakeHead });
        for (let i = 0; i < snakeBody.length - 1; i++) {
            nextBody.push({ ...snakeBody[i] });
        }
    }

    if (ateFood) {
        if (snakeBody.length === 0) {
            nextBody.push({ ...snakeHead });
        } else {
            nextBody.push({ ...snakeBody[snakeBody.length - 1] });
        }
        score += 1;
        highScore = Math.max(highScore, score);
        updateHUD();
        placeFood();
        if (Math.random() < Difficulty[activeDifficulty].powerUpChance) {
            spawnPowerUp();
        }
    }

    if (atePowerUp) {
        if (powerUp.type === 'SPEED') {
            speedBoostUntilMs = Date.now() + 6500;
        } else if (powerUp.type === 'SHIELD') {
            shieldCharges++;
        } else if (powerUp.type === 'BONUS') {
            score += 3;
            highScore = Math.max(highScore, score);
        }
        updateHUD();
        powerUp = null;
    }

    if (!powerUp && Math.random() < Difficulty[activeDifficulty].powerUpChance * 0.45) {
        spawnPowerUp();
    }

    snakeHead = nextHead;
    snakeBody = nextBody;
}

// Canvas Drawing
function drawGame() {
    ctx.clearRect(0, 0, canvas.width, canvas.height);

    drawBackground();
    drawGrid();
    drawObstacles();
    drawFood();
    drawPowerUp();
    drawSnake();
    drawParticles();
}

function drawBackground() {
    const grad = ctx.createLinearGradient(0, 0, 0, canvas.height);
    grad.addColorStop(0, '#070c18');
    grad.addColorStop(1, '#030610');
    ctx.fillStyle = grad;
    ctx.fillRect(0, 0, canvas.width, canvas.height);

    // Glowing subtle circles
    ctx.fillStyle = 'rgba(48, 255, 220, 0.04)';
    ctx.beginPath();
    ctx.arc(canvas.width - 150, 0, 180, 0, Math.PI * 2);
    ctx.fill();

    ctx.fillStyle = 'rgba(185, 46, 255, 0.04)';
    ctx.beginPath();
    ctx.arc(0, canvas.height - 150, 220, 0, Math.PI * 2);
    ctx.fill();
}

function drawGrid() {
    ctx.strokeStyle = 'rgba(110, 180, 255, 0.05)';
    ctx.lineWidth = 1;
    for (let x = 0; x <= COLS; x++) {
        ctx.beginPath();
        ctx.moveTo(x * TILE_SIZE, 0);
        ctx.lineTo(x * TILE_SIZE, canvas.height);
        ctx.stroke();
    }
    for (let y = 0; y <= ROWS; y++) {
        ctx.beginPath();
        ctx.moveTo(0, y * TILE_SIZE);
        ctx.lineTo(canvas.width, y * TILE_SIZE);
        ctx.stroke();
    }
}

function drawObstacles() {
    obstacles.forEach(obs => {
        const px = obs.x * TILE_SIZE;
        const py = obs.y * TILE_SIZE;
        
        ctx.fillStyle = 'rgba(38, 54, 86, 0.85)';
        ctx.beginPath();
        ctx.roundRect(px + 2, py + 2, TILE_SIZE - 4, TILE_SIZE - 4, 6);
        ctx.fill();

        ctx.strokeStyle = 'rgba(92, 171, 255, 0.4)';
        ctx.lineWidth = 1.5;
        ctx.stroke();
    });
}

function drawFood() {
    if (!food) return;
    const pulse = 0.86 + 0.12 * Math.sin(Date.now() / 120);
    const size = TILE_SIZE * pulse;
    const x = food.x * TILE_SIZE + (TILE_SIZE - size) / 2;
    const y = food.y * TILE_SIZE + (TILE_SIZE - size) / 2;

    // Glowing aura
    ctx.fillStyle = 'rgba(255, 68, 95, 0.35)';
    ctx.beginPath();
    ctx.arc(x + size/2, y + size/2, size/2 + 4, 0, Math.PI * 2);
    ctx.fill();

    // Red fruit body
    ctx.fillStyle = '#ff4d60';
    ctx.beginPath();
    ctx.arc(x + size/2, y + size/2, size/2, 0, Math.PI * 2);
    ctx.fill();

    // Shine reflection
    ctx.fillStyle = '#ffe0d6';
    ctx.beginPath();
    ctx.arc(x + size/3, y + size/3, size/6, 0, Math.PI * 2);
    ctx.fill();

    // Green leaf
    ctx.fillStyle = '#40b75c';
    ctx.beginPath();
    ctx.arc(x + size/2, y, size/5, 0, Math.PI * 2);
    ctx.fill();
}

function getPowerUpColor(type) {
    if (type === 'SPEED') return '#5ce1ff';
    if (type === 'SHIELD') return '#8cffb4';
    return '#ffd65c';
}

function drawPowerUp() {
    if (!powerUp) return;
    const baseColor = getPowerUpColor(powerUp.type);
    const px = powerUp.x * TILE_SIZE;
    const py = powerUp.y * TILE_SIZE;
    const pulse = 0.72 + 0.18 * Math.sin(Date.now() / 95);
    const size = TILE_SIZE * pulse;
    const offset = (TILE_SIZE - size) / 2;

    // Glow aura
    ctx.fillStyle = baseColor + '3f'; // Add transparency
    ctx.beginPath();
    ctx.arc(px + TILE_SIZE/2, py + TILE_SIZE/2, TILE_SIZE/2 + 5, 0, Math.PI * 2);
    ctx.fill();

    // Color circle
    ctx.fillStyle = baseColor;
    ctx.beginPath();
    ctx.arc(px + offset + size/2, py + offset + size/2, size/2, 0, Math.PI * 2);
    ctx.fill();

    // Inside Letter Symbol
    ctx.fillStyle = '#000000';
    ctx.font = 'bold 12px Segoe UI';
    ctx.textAlign = 'center';
    ctx.textBaseline = 'middle';
    const symbol = powerUp.type === 'SPEED' ? 'S' : powerUp.type === 'SHIELD' ? '◆' : '+';
    ctx.fillText(symbol, px + TILE_SIZE/2, py + TILE_SIZE/2);
}

function lerp(from, to, progress) {
    return from + (to - from) * progress;
}

function drawSnake() {
    // Head interpolation
    const headX = lerp(previousSnakeHead.x, snakeHead.x, animationProgress);
    const headY = lerp(previousSnakeHead.y, snakeHead.y, animationProgress);
    drawSnakeSegment(headX, headY, true);

    // Body segments interpolation
    for (let i = 0; i < snakeBody.length; i++) {
        const from = i < previousSnakeBody.length ? previousSnakeBody[i] : snakeBody[i];
        const current = snakeBody[i];
        const segX = lerp(from.x, current.x, animationProgress);
        const segY = lerp(from.y, current.y, animationProgress);
        drawSnakeSegment(segX, segY, false);
    }
}

function drawSnakeSegment(x, y, isHead) {
    const px = Math.round(x * TILE_SIZE);
    const py = Math.round(y * TILE_SIZE);

    const glowColor = isHead ? 'rgba(150, 255, 186, 0.4)' : 'rgba(70, 255, 190, 0.25)';
    const fillColor = isHead ? '#94ffad' : '#1edb8c';

    // Segment Glow
    ctx.fillStyle = glowColor;
    ctx.beginPath();
    ctx.arc(px + TILE_SIZE/2, py + TILE_SIZE/2, TILE_SIZE/2 + 3, 0, Math.PI * 2);
    ctx.fill();

    // Segment shape
    ctx.fillStyle = fillColor;
    ctx.beginPath();
    ctx.roundRect(px + 2, py + 2, TILE_SIZE - 4, TILE_SIZE - 4, 7);
    ctx.fill();
    ctx.strokeStyle = 'rgba(16, 34, 16, 0.4)';
    ctx.lineWidth = 1;
    ctx.stroke();

    if (isHead) {
        // Eyes
        ctx.fillStyle = '#08140c';
        let leftEyeX = px + 7;
        let rightEyeX = px + TILE_SIZE - 11;
        let eyeY = py + 7;

        if (directionX === -1) {
            leftEyeX = px + 5;
            rightEyeX = px + 5;
        } else if (directionX === 1) {
            leftEyeX = px + TILE_SIZE - 9;
            rightEyeX = px + TILE_SIZE - 9;
        }

        if (directionY === -1) {
            eyeY = py + 5;
        } else if (directionY === 1) {
            eyeY = py + TILE_SIZE - 9;
        }

        ctx.beginPath();
        ctx.arc(leftEyeX + 2, eyeY + 2, 2, 0, Math.PI * 2);
        ctx.arc(rightEyeX + 2, eyeY + 2, 2, 0, Math.PI * 2);
        ctx.fill();
    }
}

function drawParticles() {
    particles.forEach(p => {
        const alpha = Math.max(0, p.life / p.maxLife);
        ctx.save();
        ctx.globalAlpha = alpha;
        ctx.fillStyle = p.color;
        const size = p.size + (1.0 - alpha) * 2;
        ctx.beginPath();
        ctx.arc(p.x, p.y, size/2, 0, Math.PI * 2);
        ctx.fill();
        ctx.restore();
    });
}

// User Action Controls & Inputs
function updateHUD() {
    document.getElementById('current-score').innerText = String(score).padStart(4, '0');
    document.getElementById('high-score').innerText = String(highScore).padStart(4, '0');
    
    // Badge status
    const shieldBadge = document.getElementById('hud-shield');
    if (shieldCharges > 0) {
        shieldBadge.classList.remove('hidden');
        document.getElementById('shield-count').innerText = shieldCharges;
    } else {
        shieldBadge.classList.add('hidden');
    }

    const speedBadge = document.getElementById('hud-speed');
    if (Date.now() < speedBoostUntilMs) {
        speedBadge.classList.remove('hidden');
    } else {
        speedBadge.classList.add('hidden');
    }
}

// Keyboard Listeners
window.addEventListener('keydown', e => {
    if (e.key === 'Escape' || e.key === 'p' || e.key === 'P') {
        if (activeScreen === Screens.PLAYING) {
            togglePause();
        }
        return;
    }

    if (activeScreen !== Screens.PLAYING || isPaused || isGameOver) {
        if (e.key === 'Enter') {
            if (activeScreen === Screens.MENU) startGame();
            else if (isGameOver) startGame();
        }
        return;
    }

    switch (e.key) {
        case 'ArrowUp':
        case 'w':
        case 'W':
            if (directionY !== 1) { requestedDirectionX = 0; requestedDirectionY = -1; }
            break;
        case 'ArrowDown':
        case 's':
        case 'S':
            if (directionY !== -1) { requestedDirectionX = 0; requestedDirectionY = 1; }
            break;
        case 'ArrowLeft':
        case 'a':
        case 'A':
            if (directionX !== 1) { requestedDirectionX = -1; requestedDirectionY = 0; }
            break;
        case 'ArrowRight':
        case 'd':
        case 'D':
            if (directionX !== -1) { requestedDirectionX = 1; requestedDirectionY = 0; }
            break;
    }
});

// Mobile Controls
function handleDirectionInput(dx, dy) {
    if (activeScreen !== Screens.PLAYING || isPaused || isGameOver) return;
    
    if (dx !== 0 && directionX !== -dx) {
        requestedDirectionX = dx;
        requestedDirectionY = 0;
    } else if (dy !== 0 && directionY !== -dy) {
        requestedDirectionX = 0;
        requestedDirectionY = dy;
    }
}

// Swipe gestures
let touchStartX = 0;
let touchStartY = 0;

window.addEventListener('touchstart', e => {
    touchStartX = e.changedTouches[0].screenX;
    touchStartY = e.changedTouches[0].screenY;
}, { passive: true });

window.addEventListener('touchend', e => {
    if (activeScreen !== Screens.PLAYING || isPaused || isGameOver) return;

    const diffX = e.changedTouches[0].screenX - touchStartX;
    const diffY = e.changedTouches[0].screenY - touchStartY;
    
    const threshold = 30; // Min pixels for gesture
    if (Math.abs(diffX) > Math.abs(diffY)) {
        if (Math.abs(diffX) > threshold) {
            handleDirectionInput(diffX > 0 ? 1 : -1, 0);
        }
    } else {
        if (Math.abs(diffY) > threshold) {
            handleDirectionInput(0, diffY > 0 ? 1 : -1);
        }
    }
}, { passive: true });

// D-Pad Event listeners
document.getElementById('dpad-up').addEventListener('click', () => handleDirectionInput(0, -1));
document.getElementById('dpad-down').addEventListener('click', () => handleDirectionInput(0, 1));
document.getElementById('dpad-left').addEventListener('click', () => handleDirectionInput(-1, 0));
document.getElementById('dpad-right').addEventListener('click', () => handleDirectionInput(1, 0));

// Navigation click events
document.getElementById('btn-play').addEventListener('click', () => {
    playToneSequence([880, 1174], [35, 45], 0.05);
    startGame();
});

document.getElementById('btn-settings').addEventListener('click', () => {
    playToneSequence([880, 1174], [35, 45], 0.05);
    showScreen(Screens.SETTINGS);
});

document.getElementById('btn-leaderboard').addEventListener('click', () => {
    playToneSequence([880, 1174], [35, 45], 0.05);
    renderLeaderboard();
    showScreen(Screens.LEADERBOARD);
});

document.getElementById('btn-settings-back').addEventListener('click', () => {
    playToneSequence([880, 1174], [35, 45], 0.05);
    showScreen(Screens.MENU);
});

document.getElementById('btn-leaderboard-back').addEventListener('click', () => {
    playToneSequence([880, 1174], [35, 45], 0.05);
    showScreen(Screens.MENU);
});

document.getElementById('btn-pause-toggle').addEventListener('click', togglePause);
document.getElementById('btn-resume').addEventListener('click', togglePause);
document.getElementById('btn-restart').addEventListener('click', () => {
    playToneSequence([880, 1174], [35, 45], 0.05);
    startGame();
});

document.getElementById('btn-menu-from-pause').addEventListener('click', () => {
    playToneSequence([880, 1174], [35, 45], 0.05);
    resetRound(false);
    showScreen(Screens.MENU);
});

document.getElementById('btn-retry').addEventListener('click', () => {
    playToneSequence([880, 1174], [35, 45], 0.05);
    startGame();
});

document.getElementById('btn-menu-from-over').addEventListener('click', () => {
    playToneSequence([880, 1174], [35, 45], 0.05);
    resetRound(false);
    showScreen(Screens.MENU);
});

// Settings Events
const diffBtns = {
    EASY: document.getElementById('difficulty-easy'),
    NORMAL: document.getElementById('difficulty-normal'),
    HARD: document.getElementById('difficulty-hard')
};

function selectDifficulty(diff) {
    playToneSequence([880, 1174], [35, 45], 0.05);
    activeDifficulty = diff;
    Object.keys(diffBtns).forEach(k => {
        diffBtns[k].classList.remove('active');
    });
    diffBtns[diff].classList.add('active');
}

diffBtns.EASY.addEventListener('click', () => selectDifficulty('EASY'));
diffBtns.NORMAL.addEventListener('click', () => selectDifficulty('NORMAL'));
diffBtns.HARD.addEventListener('click', () => selectDifficulty('HARD'));

const musicBtn = document.getElementById('audio-music');
const sfxBtn = document.getElementById('audio-sfx');

musicBtn.addEventListener('click', () => {
    musicEnabled = !musicEnabled;
    playToneSequence([880, 1174], [35, 45], 0.05);
    if (musicEnabled) {
        musicBtn.classList.add('active');
        musicBtn.innerText = 'MUSIC: ON';
    } else {
        musicBtn.classList.remove('active');
        musicBtn.innerText = 'MUSIC: OFF';
    }
});

sfxBtn.addEventListener('click', () => {
    sfxEnabled = !sfxEnabled;
    playToneSequence([880, 1174], [35, 45], 0.05);
    if (sfxEnabled) {
        sfxBtn.classList.add('active');
        sfxBtn.innerText = 'SOUND FX: ON';
    } else {
        sfxBtn.classList.remove('active');
        sfxBtn.innerText = 'SOUND FX: OFF';
    }
});

// Leaderboard Database Logic
function loadLeaderboard() {
    try {
        const data = localStorage.getItem('snakegame_leaderboard');
        leaderboard = data ? JSON.parse(data) : [];
    } catch (e) {
        leaderboard = [];
    }
    highScore = leaderboard.length > 0 ? leaderboard[0].score : 0;
    updateHUD();
}

function saveScore() {
    if (score <= 0) return;
    leaderboard.push({
        name: 'Player',
        score: score,
        timestamp: Date.now()
    });
    leaderboard.sort((a, b) => b.score - a.score || a.timestamp - b.timestamp);
    if (leaderboard.length > 8) {
        leaderboard.splice(8);
    }
    highScore = leaderboard.length > 0 ? leaderboard[0].score : Math.max(highScore, score);
    updateHUD();
    try {
        localStorage.setItem('snakegame_leaderboard', JSON.stringify(leaderboard));
    } catch (e) {}
}

function renderLeaderboard() {
    const list = document.getElementById('leaderboard-entries');
    list.innerHTML = '';
    
    if (leaderboard.length === 0) {
        list.innerHTML = '<tr><td colspan="3" style="text-align: center; color: rgba(255,255,255,0.4)">No scores yet. Play a round!</td></tr>';
        return;
    }

    leaderboard.forEach((entry, i) => {
        const dateStr = new Date(entry.timestamp).toLocaleDateString([], { month: 'short', day: 'numeric' });
        const tr = document.createElement('tr');
        tr.innerHTML = `
            <td>#${i + 1}</td>
            <td>${entry.name} (${dateStr})</td>
            <td>${entry.score}</td>
        `;
        list.appendChild(tr);
    });
}

document.getElementById('btn-clear-leaderboard').addEventListener('click', () => {
    playToneSequence([880, 1174], [35, 45], 0.05);
    leaderboard = [];
    highScore = 0;
    updateHUD();
    renderLeaderboard();
    try {
        localStorage.removeItem('snakegame_leaderboard');
    } catch (e) {}
});

// Initialize elements
loadLeaderboard();
resetRound(false);
showScreen(Screens.MENU);

// Register Service Worker for PWA (Mobile Installation)
if ('serviceWorker' in navigator) {
    window.addEventListener('load', () => {
        navigator.serviceWorker.register('sw.js')
            .then(reg => console.log('Service Worker registered successfully:', reg.scope))
            .catch(err => console.error('Service Worker registration failed:', err));
    });
}
