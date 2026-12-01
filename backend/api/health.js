const { handleCors, OWNER, REPO } = require('./_lib/github');

module.exports = async function handler(req, res) {
  if (handleCors(req, res)) return;
  return res.status(200).json({
    ok: true,
    service: 'nox-store-api',
    repo: `${OWNER}/${REPO}`,
    githubConfigured: Boolean((process.env.GITHUB_TOKEN || '').trim()),
    adminSecretConfigured: Boolean((process.env.ADMIN_SECRET || '').trim()),
  });
};
