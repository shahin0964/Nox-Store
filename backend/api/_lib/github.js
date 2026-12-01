const OWNER = process.env.GITHUB_OWNER || 'shahin0964';
const REPO = process.env.GITHUB_REPO || 'Nox-Store';
const BRANCH = process.env.GITHUB_BRANCH || 'main';

function getToken() {
  const token = process.env.GITHUB_TOKEN || '';
  if (!token.trim()) {
    throw new Error('Server missing GITHUB_TOKEN environment variable');
  }
  return token.trim();
}

function apiHeaders(token) {
  return {
    Authorization: `Bearer ${token}`,
    Accept: 'application/vnd.github+json',
    'User-Agent': 'NoxStore-Vercel-API/1.0',
    'Content-Type': 'application/json',
  };
}

/**
 * Reads a JSON file from the GitHub repository via Contents API.
 * Returns { data, sha } or { data: fallback, sha: null } if the file doesn't exist yet.
 */
async function readRepoJson(filePath, fallback) {
  const token = process.env.GITHUB_TOKEN ? process.env.GITHUB_TOKEN.trim() : '';
  const url = `https://api.github.com/repos/${OWNER}/${REPO}/contents/${filePath}?ref=${encodeURIComponent(BRANCH)}`;

  const headers = {
    Accept: 'application/vnd.github+json',
    'User-Agent': 'NoxStore-Vercel-API/1.0',
  };
  if (token) {
    headers.Authorization = `Bearer ${token}`;
  }

  const res = await fetch(url, { headers, cache: 'no-store' });
  if (res.status === 404) {
    return { data: fallback, sha: null };
  }
  if (!res.ok) {
    const text = await res.text();
    throw new Error(`GitHub GET ${filePath} failed (${res.status}): ${text}`);
  }

  const meta = await res.json();
  const decoded = Buffer.from((meta.content || '').replace(/\n/g, ''), 'base64').toString('utf8');
  const data = decoded.trim() ? JSON.parse(decoded) : fallback;
  return { data, sha: meta.sha };
}

/**
 * Writes a JSON object back to the GitHub repository via Contents API.
 */
async function writeRepoJson(filePath, data, sha, commitMessage) {
  const token = getToken();
  const url = `https://api.github.com/repos/${OWNER}/${REPO}/contents/${filePath}`;
  const content = Buffer.from(JSON.stringify(data, null, 2) + '\n', 'utf8').toString('base64');

  const body = {
    message: commitMessage,
    content,
    branch: BRANCH,
  };
  if (sha) {
    body.sha = sha;
  }

  const res = await fetch(url, {
    method: 'PUT',
    headers: apiHeaders(token),
    body: JSON.stringify(body),
  });

  if (!res.ok) {
    const text = await res.text();
    const err = new Error(`GitHub PUT ${filePath} failed (${res.status}): ${text}`);
    err.status = res.status;
    throw err;
  }
  return res.json();
}

/**
 * Verifies admin caller using either:
 * 1) x-admin-secret matching ADMIN_SECRET env var, OR
 * 2) Authorization: Bearer <github_oauth_token> belonging to OWNER (shahin0964).
 */
async function verifyAdmin(req) {
  const adminSecret = (process.env.ADMIN_SECRET || '').trim();
  const providedSecret = String(req.headers['x-admin-secret'] || '').trim();
  if (adminSecret && providedSecret && providedSecret === adminSecret) {
    return { ok: true, via: 'secret' };
  }

  const auth = String(req.headers.authorization || '');
  if (auth.startsWith('Bearer ')) {
    const userToken = auth.slice(7).trim();
    if (userToken) {
      const res = await fetch('https://api.github.com/user', {
        headers: {
          Authorization: `Bearer ${userToken}`,
          'User-Agent': 'NoxStore-Vercel-API/1.0',
        },
        cache: 'no-store',
      });
      if (res.ok) {
        const user = await res.json();
        if (String(user.login || '').toLowerCase() === OWNER.toLowerCase()) {
          return { ok: true, via: 'github_oauth', login: user.login };
        }
      }
    }
  }

  return { ok: false };
}

function handleCors(req, res) {
  if (req.method === 'OPTIONS') {
    res.status(204).end();
    return true;
  }
  return false;
}

module.exports = {
  OWNER,
  REPO,
  readRepoJson,
  writeRepoJson,
  verifyAdmin,
  handleCors,
};
