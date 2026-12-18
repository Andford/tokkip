<?php
// GET api/versiones.php → {"checked": …, "apps": {"healthy-pc": {"version", "date", "url", "notes", "assets"}, …}}
declare(strict_types=1);
require __DIR__ . '/lib.php';
header('Content-Type: application/json; charset=utf-8');
header('Cache-Control: public, max-age=300');
echo json_encode(versions(), JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES);
