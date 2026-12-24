import express from 'express';
import fs from 'node:fs/promises';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import JSZip from 'jszip';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);

// Resolve workspace root reliably in both dev (tsx server.ts) and prod (node dist/server.js)
const WORKSPACE_ROOT = path.basename(__dirname) === 'dist' ? path.resolve(__dirname, '..') : __dirname;
const MOD_ROOT = path.resolve(WORKSPACE_ROOT, 'minecraft-mod', 'bazaarflipper');
const HYPIXEL_BAZAAR_URL = 'https://api.hypixel.net/v2/skyblock/bazaar';
const CACHE_TTL_MS = 30_000;

interface ModFileEntry {
  path: string;
  size: number;
  content: string;
}

let cachedBazaarPayload: { fetchedAt: number; data: unknown } | null = null;

async function collectModFiles(dir: string, baseDir: string, out: ModFileEntry[]): Promise<void> {
  const entries = await fs.readdir(dir, { withFileTypes: true });
  for (const entry of entries) {
    const fullPath = path.join(dir, entry.name);
    const resolved = path.resolve(fullPath);
    if (!resolved.startsWith(baseDir)) {
      continue;
    }
    if (entry.isDirectory()) {
      await collectModFiles(resolved, baseDir, out);
    } else if (entry.isFile()) {
      const content = await fs.readFile(resolved, 'utf8');
      const relPath = path.relative(baseDir, resolved).split(path.sep).join('/');
      out.push({
        path: relPath,
        size: Buffer.byteLength(content, 'utf8'),
        content,
      });
    }
  }
}

async function getSortedModFiles(): Promise<ModFileEntry[]> {
  const files: ModFileEntry[] = [];
  await collectModFiles(MOD_ROOT, MOD_ROOT, files);
  files.sort((a, b) => a.path.localeCompare(b.path));
  return files;
}

async function startServer() {
  const app = express();
  const port = Number(process.env.PORT) || 3000;

  // Live proxy to the official public Hypixel Bazaar API v2 (no API key required).
  app.get('/api/bazaar', async (req, res) => {
    const force = req.query.force === '1';
    const now = Date.now();
    if (!force && cachedBazaarPayload && now - cachedBazaarPayload.fetchedAt < CACHE_TTL_MS) {
      res.setHeader('Cache-Control', 'no-store');
      res.json(cachedBazaarPayload.data);
      return;
    }

    const controller = new AbortController();
    const timeout = setTimeout(() => controller.abort(), 15_000);
    try {
      const upstream = await fetch(HYPIXEL_BAZAAR_URL, {
        headers: {
          Accept: 'application/json',
          'User-Agent': 'BazaarFlipAssistant-Web/1.0.0',
        },
        signal: controller.signal,
      });
      if (!upstream.ok) {
        throw new Error(`Hypixel API returned HTTP ${upstream.status}`);
      }
      const data = await upstream.json();
      if (!data || data.success !== true || typeof data.products !== 'object') {
        throw new Error('Hypixel API returned an unexpected payload');
      }
      cachedBazaarPayload = { fetchedAt: now, data };
      res.setHeader('Cache-Control', 'no-store');
      res.json(data);
    } catch (err) {
      if (cachedBazaarPayload) {
        res.setHeader('X-Cache-Fallback', 'stale');
        res.json(cachedBazaarPayload.data);
        return;
      }
      const message = err instanceof Error ? err.message : 'Unable to reach Hypixel Bazaar API';
      res.status(502).json({ success: false, error: message });
    } finally {
      clearTimeout(timeout);
    }
  });

  // Returns the real directory tree and source files from minecraft-mod/bazaarflipper.
  app.get('/api/mod/tree', async (_req, res) => {
    try {
      const files = await getSortedModFiles();
      res.json({ rootName: 'bazaarflipper', files });
    } catch (err) {
      const message = err instanceof Error ? err.message : 'Failed to read mod project files';
      res.status(500).json({ error: message });
    }
  });

  // Streams a ready-to-build ZIP archive of the complete Fabric 26.2+ mod project.
  app.get('/api/mod/download', async (_req, res) => {
    try {
      const files = await getSortedModFiles();
      const zip = new JSZip();
      const rootFolder = zip.folder('bazaarflipper');
      if (!rootFolder) {
        throw new Error('Failed to initialize ZIP archive');
      }
      for (const file of files) {
        rootFolder.file(file.path, file.content);
      }
      const buffer = await zip.generateAsync({ type: 'nodebuffer', compression: 'DEFLATE' });
      res.setHeader('Content-Type', 'application/zip');
      res.setHeader('Content-Disposition', 'attachment; filename="bazaarflipper-fabric-26.2.zip"');
      res.setHeader('Content-Length', String(buffer.length));
      res.send(buffer);
    } catch (err) {
      const message = err instanceof Error ? err.message : 'Failed to generate ZIP archive';
      res.status(500).json({ error: message });
    }
  });

  if (process.env.NODE_ENV === 'production') {
    const distDir = path.resolve(WORKSPACE_ROOT, 'dist');
    app.use(express.static(distDir));
    app.get('*', (_req, res) => {
      res.sendFile(path.join(distDir, 'index.html'));
    });
  } else {
    const { createServer: createViteServer } = await import('vite');
    const vite = await createViteServer({
      server: {
        middlewareMode: true,
        hmr: false,
        ws: false,
      },
      appType: 'spa',
    });
    // In AI Studio dev mode HMR is disabled; keep all Vite client exports (e.g. updateStyle)
    // while removing the WebSocket transport.connect() call that fails in middlewareMode.
    app.get('/@vite/client', async (req, res, next) => {
      try {
        const result = await vite.transformRequest(req.originalUrl);
        if (!result) {
          next();
          return;
        }
        const code = result.code.replace(
          'transport.connect(createHMRHandler(handleMessage));',
          '/* WebSocket HMR disabled in middlewareMode */'
        );
        res.setHeader('Content-Type', 'application/javascript');
        res.setHeader('Cache-Control', 'no-cache');
        res.send(code);
      } catch (err) {
        next(err);
      }
    });
    app.use(vite.middlewares);
  }

  app.listen(port, '0.0.0.0', () => {
    console.log(`BazaarFlip Assistant listening on http://localhost:${port}`);
  });
}

startServer().catch((err) => {
  console.error('Server failed to start:', err);
  process.exit(1);
});
