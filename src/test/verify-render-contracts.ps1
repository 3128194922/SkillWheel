$ErrorActionPreference = 'Stop'

$clientRoot = Join-Path $PSScriptRoot '..\main\java\com\uniye\skillwheel\client'
$hud = Get-Content -Raw -LiteralPath (Join-Path $clientRoot 'HudRenderer.java')
$radial = Get-Content -Raw -LiteralPath (Join-Path $clientRoot 'RadialMenuScreen.java')
$cached = Get-Content -Raw -LiteralPath (Join-Path $clientRoot 'CachedItemRenderer.java')
$keys = Get-Content -Raw -LiteralPath (Join-Path $clientRoot 'KeyBindings.java')
$init = Get-Content -Raw -LiteralPath (Join-Path $clientRoot 'ClientInit.java')

if ($hud -notmatch 'cachedModels' -or
    $hud -notmatch 'mc\.screen != null' -or
    $hud -notmatch 'getItemRenderer\(\)\.getModel' -or
    $hud -notmatch 'CachedItemRenderer\.render') {
    throw 'RED: HUD must skip screen-open scans and render tick-cached BakedModels.'
}

if ($radial -notmatch 'cachedModels' -or
    $radial -notmatch 'refreshModels' -or
    $radial -notmatch 'cachedNames' -or
    $radial -notmatch 'cooldownRemaining' -or
    $radial -notmatch 'remainingA1' -or
    $radial -notmatch '0x66595959' -or
    $radial -notmatch '0xAAFFFFFF' -or
    $radial -match 'cooldownText' -or
    $radial -notmatch 'CachedItemRenderer\.render') {
    throw 'RED: radial menu must use gray base sectors, a draining white cooldown bar and no percentage text.'
}

if ($cached -notmatch 'ItemDisplayContext\.GUI' -or
    $cached -notmatch 'OverlayTexture\.NO_OVERLAY' -or
    $cached -notmatch 'Lighting\.setupForFlatItems' -or
    $cached -notmatch 'Lighting\.setupFor3DItems' -or
    $cached -notmatch 'g\.flush\(\)') {
    throw 'RED: cached item renderer no longer mirrors vanilla GUI lighting and flushing.'
}

if ($keys -notmatch 'GLFW_KEY_Q' -or $keys -match 'GLFW_KEY_R') {
    throw 'RED: SkillWheel default open key must avoid the pack-wide R conflict.'
}

if ($init -notmatch 'warnOnKeyConflict' -or $init -notmatch 'conflicts with') {
    throw 'RED: persisted key conflicts must be logged once for existing users.'
}

Write-Output 'PASS: SkillWheel render cache, hover cache and key conflict contracts are present.'
