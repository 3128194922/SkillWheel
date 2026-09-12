$ErrorActionPreference = 'Stop'

$inputStatePath = Join-Path $PSScriptRoot '..\main\java\com\uniye\skillwheel\client\ClientInputState.java'
$mixinPath = Join-Path $PSScriptRoot '..\main\java\com\uniye\skillwheel\mixin\client\MovementMixin.java'
$sprintMixinPath = Join-Path $PSScriptRoot '..\main\java\com\uniye\skillwheel\mixin\client\SprintKeyDownMixin.java'
$configPath = Join-Path $PSScriptRoot '..\main\resources\skillwheel.mixins.json'
$inputStateSource = Get-Content -Raw -LiteralPath $inputStatePath
$mixinSource = Get-Content -Raw -LiteralPath $mixinPath
$sprintMixinSource = Get-Content -Raw -LiteralPath $sprintMixinPath
$configSource = Get-Content -Raw -LiteralPath $configPath

if ($mixinSource -notmatch 'method = "aiStep"' -or
    $mixinSource -notmatch 'Input;tick\(ZF\)V' -or
    $mixinSource -notmatch 'RadialMenuScreen') {
    throw 'RED: LocalPlayer.aiStep movement mixin is missing.'
}

if ($sprintMixinSource -notmatch 'target = "Lnet/minecraft/client/KeyMapping;isDown\(\)Z"' -or
    $sprintMixinSource -notmatch 'isRawKeyDown') {
    throw 'RED: sprint key raw-state compatibility mixin is missing.'
}

if ($configSource -notmatch 'client\.MovementMixin' -or
    $configSource -notmatch 'client\.SprintKeyDownMixin' -or
    $configSource -notmatch 'skillwheel\.refmap\.json') {
    throw 'RED: movement mixin is not registered in skillwheel.mixins.json.'
}

if ($inputStateSource -notmatch 'KeyMapping\.setAll\(\)' -or
    $inputStateSource -notmatch 'input\.forwardImpulse' -or
    $inputStateSource -notmatch 'input\.leftImpulse') {
    throw 'RED: movement input refresh does not restore key mappings and player input.'
}

Write-Output 'PASS: wheel movement input forwarding contract is present.'
