<?php
// /descargar/<app>[/<qué>] → the app's latest file, to share one link that
// never goes stale: /descargar/healthy-pc, /descargar/tokkip, /descargar/tokkip/reloj.
declare(strict_types=1);
require __DIR__ . '/lib.php';

const PICK = [
    'tokkip' => ['' => '/^Tokkip-\d/', 'reloj' => '/^Tokkip-Reloj/', 'caratula' => '/^Tokkip-Caratula/'],
    'fit' => ['' => '/^TokkipFit-\d/', 'reloj' => '/^TokkipFit-Reloj/'],
];
$app = (string)($_GET['app'] ?? '');
$what = strtolower((string)($_GET['que'] ?? ''));
$r = ((array)versions()['apps'])[$app] ?? null;
$re = PICK[$app][$what] ?? '/\.(exe|apk)$/';
foreach ($r['assets'] ?? [] as $a) {
    if (preg_match($re, $a['name'])) {
        header('Cache-Control: no-store');
        header('Location: ' . $a['url'], true, 302);
        exit;
    }
}
header('Location: /#descargar', true, 302);
