const { handleCors, readRepoJson, writeRepoJson } = require('./_lib/github');

module.exports = async function handler(req, res) {
  if (handleCors(req, res)) return;
  if (req.method !== 'POST') {
    return res.status(405).json({ error: 'Method not allowed' });
  }

  try {
    const body = typeof req.body === 'string' ? JSON.parse(req.body) : (req.body || {});
    const packageName = String(body.packageName || '').trim();
    const name = String(body.name || '').trim();
    const downloadUrl = String(body.downloadUrl || '').trim();

    if (!packageName || !name || !downloadUrl) {
      return res.status(400).json({ error: 'packageName, name, and downloadUrl are required' });
    }

    const submission = {
      id: String(body.id || packageName.replace(/\./g, '_')),
      packageName,
      name,
      developer: String(body.developer || body.submittedBy || 'Nox Developer').trim(),
      developerEmail: String(body.developerEmail || '').trim(),
      developerWebsite: String(body.developerWebsite || '').trim(),
      developerLocation: String(body.developerLocation || '').trim(),
      developerBio: String(body.developerBio || '').trim(),
      category: String(body.category || 'Tools').trim(),
      summary: String(body.summary || '').trim(),
      description: String(body.description || body.summary || '').trim(),
      iconUrl: String(body.iconUrl || '').trim(),
      bannerUrl: String(body.bannerUrl || '').trim(),
      screenshots: Array.isArray(body.screenshots) ? body.screenshots : [],
      latestVersionCode: Number(body.latestVersionCode || 1),
      latestVersionName: String(body.latestVersionName || '1.0.0').trim(),
      downloadUrl,
      sizeBytes: Number(body.sizeBytes || 0),
      githubRepo: String(body.githubRepo || '').trim(),
      changelog: Array.isArray(body.changelog) ? body.changelog : ['Submitted via Nox Developer Studio'],
      minSdk: Number(body.minSdk || 26),
      targetSdk: Number(body.targetSdk || 35),
      isFeatured: false,
      isSelfApp: false,
      releaseTrack: String(body.releaseTrack || 'production').toLowerCase() === 'beta' ? 'beta' : 'production',
      sha256: String(body.sha256 || '').trim().toLowerCase(),
      submittedBy: String(body.submittedBy || body.developer || '').trim(),
      submittedAt: Date.now(),
      publishedAt: Number(body.publishedAt || Date.now()),
      status: 'pending',
    };

    // Check developer status (ban / trusted / badge) in developers.json
    const githubOwner = String(body.githubRepo || '').split('/')[0].trim().toLowerCase();
    const submittedUser = String(body.submittedByUsername || githubOwner || '').trim().toLowerCase();
    let matchedDev = null;
    if (submittedUser) {
      const { data: devsDoc } = await readRepoJson('developers.json', { version: 1, developers: [] });
      const devList = Array.isArray(devsDoc.developers) ? devsDoc.developers : [];
      matchedDev = devList.find((d) => String(d.username || '').toLowerCase() === submittedUser) || null;
    }

    if (matchedDev && matchedDev.isBanned) {
      return res.status(403).json({ error: 'Your developer account is suspended by the Store Admin.' });
    }

    if (matchedDev) {
      submission.isDevVerified = Boolean(matchedDev.isVerified);
      submission.devBadgeLevel = String(matchedDev.badgeLevel || 'Starter');
    }

    // Trusted developers bypass pending queue and publish directly to apps.json
    if (matchedDev && matchedDev.isTrusted) {
      const { data: appsDoc, sha: appsSha } = await readRepoJson('apps.json', {
        storeName: 'Nox Store',
        version: 1,
        apps: [],
      });
      const liveEntry = { ...submission };
      delete liveEntry.submittedBy;
      delete liveEntry.submittedAt;
      delete liveEntry.status;
      liveEntry.publishedAt = Date.now();

      const existingApps = Array.isArray(appsDoc.apps) ? appsDoc.apps : [];
      const nextApps = existingApps.filter((a) => a.packageName !== packageName);
      nextApps.push(liveEntry);
      appsDoc.apps = nextApps;
      appsDoc.lastUpdated = String(Date.now());

      await writeRepoJson(
        'apps.json',
        appsDoc,
        appsSha,
        `feat(store): auto-publish ${name} (${packageName}) [Trusted]`
      );

      return res.status(200).json({
        ok: true,
        status: 'approved',
        packageName,
        message: `${name} published live (Trusted Developer)!`,
      });
    }

    const { data: pendingDoc, sha } = await readRepoJson('pending_apps.json', {
      version: 1,
      lastUpdated: String(Date.now()),
      apps: [],
    });

    const apps = Array.isArray(pendingDoc.apps) ? pendingDoc.apps : [];
    const filtered = apps.filter((a) => a.packageName !== packageName);
    filtered.unshift(submission);

    const updated = {
      version: 1,
      lastUpdated: String(Date.now()),
      apps: filtered,
    };

    await writeRepoJson(
      'pending_apps.json',
      updated,
      sha,
      `chore(registry): queue pending app ${name} (${packageName})`
    );

    return res.status(200).json({
      ok: true,
      status: 'pending',
      packageName,
      message: `${name} submitted for admin approval`,
    });
  } catch (err) {
    return res.status(500).json({ error: err.message || 'Submission failed' });
  }
};
