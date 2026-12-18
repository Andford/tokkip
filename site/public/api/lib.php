<?php
// What every app has published on GitHub, for this site: asked to GitHub's
// public API from the server (the visitor's browser talks only to this site)
// and kept 10 minutes in cache/, so GitHub's limit for anonymous calls is
// never reached. If GitHub doesn't answer, the last good answer is served.

declare(strict_types=1);

const APPS = [
    // id => [repo, tag prefix]; the CI publishes <prefix><version>
    'tokkip' => ['Andford/tokkip', 'tokkip-v'],
    'pc' => ['Andford/tokkip', 'pc-v'],
    'notas' => ['Andford/tokkip', 'notas-v'],
    'notas-pc' => ['Andford/tokkip', 'notas-pc-v'],
    'fit' => ['Andford/tokkip', 'fit-v'],
    'healthy-pc' => ['Andford/tokkiphealth', 'pc-v'],
    'health' => ['Andford/tokkiphealth', 'android-v'],
];
const CACHE = __DIR__ . '/cache/versiones.json';
const FRESH = 600;

function github(string $repo): ?array {
    $ch = curl_init("https://api.github.com/repos/$repo/releases?per_page=60");
    curl_setopt_array($ch, [
        CURLOPT_RETURNTRANSFER => true,
        CURLOPT_TIMEOUT => 10,
        CURLOPT_HTTPHEADER => ['Accept: application/vnd.github+json', 'User-Agent: tokkip.loperstack.com'],
    ]);
    $body = curl_exec($ch);
    $code = curl_getinfo($ch, CURLINFO_HTTP_CODE);
    curl_close($ch);
    if ($code !== 200 || !$body) return null;
    $list = json_decode($body, true);
    return is_array($list) ? $list : null;
}

/** "- fix(ui): tokkip se ve…" → "Tokkip se ve…" */
function note(string $line): string {
    $line = preg_replace('/^[-*]\s*/', '', trim($line));
    $line = preg_replace('/^[a-z]+(\([^)]*\))?!?:\s*/', '', $line);
    return mb_strtoupper(mb_substr($line, 0, 1)) . mb_substr($line, 1);
}

function newest(array $releases, string $prefix): ?array {
    $best = null;
    foreach ($releases as $r) {
        if ($r['draft'] || !str_starts_with($r['tag_name'], $prefix)) continue;
        $v = substr($r['tag_name'], strlen($prefix));
        if (!preg_match('/^\d+(\.\d+)*/', $v)) continue;
        if (!$best || version_compare($v, $best['version'], '>')) {
            $notes = array_values(array_filter(array_map('note', preg_split('/\R/', (string)$r['body'])), 'strlen'));
            $best = [
                'version' => $v,
                'date' => $r['published_at'],
                'url' => $r['html_url'],
                'notes' => array_slice($notes, 0, 12),
                'assets' => array_map(fn($a) => ['name' => $a['name'], 'url' => $a['browser_download_url'], 'size' => $a['size']], $r['assets']),
            ];
        }
    }
    return $best;
}

function versions(): array {
    $cached = is_file(CACHE) ? json_decode((string)file_get_contents(CACHE), true) : null;
    if ($cached && time() - ($cached['checked'] ?? 0) < FRESH) return $cached;
    $by = [];
    foreach (array_unique(array_column(APPS, 0)) as $repo) {
        $list = github($repo);
        if ($list === null) return $cached ?: ['checked' => 0, 'apps' => new stdClass()];
        $by[$repo] = $list;
    }
    $apps = [];
    foreach (APPS as $id => [$repo, $prefix]) {
        if ($r = newest($by[$repo], $prefix)) $apps[$id] = $r;
    }
    $out = ['checked' => time(), 'apps' => $apps ?: new stdClass()];
    if (!is_dir(dirname(CACHE))) mkdir(dirname(CACHE), 0755, true);
    file_put_contents(CACHE, json_encode($out, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES), LOCK_EX);
    return $out;
}
