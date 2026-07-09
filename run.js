const http = require('http');
const fs = require('fs');
const path = require('path');
const os = require('os');
const { execSync } = require('child_process');

// 1. Install dependencies if node_modules doesn't exist
const qrcodeTerminalPath = path.join(__dirname, 'node_modules', 'qrcode-terminal');
if (!fs.existsSync(qrcodeTerminalPath)) {
    console.log('Installing dependencies (qrcode-terminal)...');
    try {
        execSync('npm install --no-audit --no-fund', { stdio: 'inherit', cwd: __dirname });
    } catch (e) {
        console.error('Failed to install npm packages. Attempting fallback...', e.message);
    }
}

let qrcode;
try {
    qrcode = require('qrcode-terminal');
} catch (e) {
    console.error('Could not load qrcode-terminal package. QR code display will be skipped.');
}

// 2. Compile Java & Build JAR
try {
    console.log('Compiling Java source files...');
    if (!fs.existsSync('bin')) {
        fs.mkdirSync('bin');
    }
    // We compile src/*.java
    execSync('javac -d bin src/App.java src/SnakeGame.java src/leyListener.java', { stdio: 'inherit' });
    console.log('Java classes compiled successfully.');

    // Packaging JAR
    let jarPath = 'jar';
    const possibleJarPaths = [
        'jar',
        'C:\\Program Files\\Java\\jdk-25\\bin\\jar.exe',
        'C:\\Program Files\\Java\\jdk-22\\bin\\jar.exe'
    ];
    for (const p of possibleJarPaths) {
        try {
            execSync(`"${p}" --version`, { stdio: 'ignore' });
            jarPath = p;
            break;
        } catch (e) {
            // ignore and try next
        }
    }
    console.log(`Using jar utility: ${jarPath}`);
    console.log('Packaging compiled files into SnakeGame.jar...');
    execSync(`"${jarPath}" cvfe SnakeGame.jar App -C bin .`, { stdio: 'inherit' });
    console.log('SnakeGame.jar built successfully!');
} catch (err) {
    console.error('Failed to compile or build Java JAR:', err.message);
    console.log('Starting server anyway to play Web version...');
}

// 3. Find Local IP address
function getLocalIP() {
    const interfaces = os.networkInterfaces();
    for (const name of Object.keys(interfaces)) {
        for (const iface of interfaces[name]) {
            if (iface.family === 'IPv4' && !iface.internal) {
                return iface.address;
            }
        }
    }
    return '127.0.0.1';
}

const localIP = getLocalIP();
const PORT = 8080;
const gameURL = `http://${localIP}:${PORT}`;

// 4. Set up HTTP Server
const server = http.createServer((req, res) => {
    let filePath = req.url;
    if (filePath === '/' || filePath === '/index.html') {
        filePath = '/web/index.html';
    } else if (filePath === '/style.css') {
        filePath = '/web/style.css';
    } else if (filePath === '/app.js') {
        filePath = '/web/app.js';
    } else if (filePath === '/SnakeGame.jar') {
        filePath = '/SnakeGame.jar';
    } else {
        res.writeHead(404, { 'Content-Type': 'text/plain' });
        res.end('404 Not Found');
        return;
    }

    const fullPath = path.join(__dirname, filePath);
    fs.readFile(fullPath, (err, data) => {
        if (err) {
            res.writeHead(500, { 'Content-Type': 'text/plain' });
            res.end(`500 Server Error: ${err.message}`);
            return;
        }

        let contentType = 'text/html';
        if (filePath.endsWith('.css')) {
            contentType = 'text/css';
        } else if (filePath.endsWith('.js')) {
            contentType = 'application/javascript';
        } else if (filePath.endsWith('.jar')) {
            contentType = 'application/java-archive';
            res.writeHead(200, {
                'Content-Type': contentType,
                'Content-Disposition': 'attachment; filename="SnakeGame.jar"',
                'Content-Length': data.length
            });
            res.end(data);
            return;
        }

        res.writeHead(200, { 'Content-Type': contentType });
        res.end(data);
    });
});

server.listen(PORT, () => {
    console.log('\n==================================================');
    console.log('🎮  SNAKE GAME LOCAL WEB SERVER RUNNING 🎮');
    console.log(`🔗  URL: ${gameURL}`);
    console.log('==================================================\n');
    console.log('Scan the QR code below to play on your mobile phone');
    console.log('or download the desktop JAR on another PC:\n');

    if (qrcode) {
        qrcode.generate(gameURL, { small: true });
    } else {
        console.log(`Please open: ${gameURL}`);
    }

    console.log('\nTo play on this PC, visit: http://localhost:' + PORT);
    console.log('Press Ctrl+C to stop the server.\n');
});
