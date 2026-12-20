// NeigeEngine loads this file through NeigeItems' Nashorn action manager.
// Keep helpers small and ES6-compatible; GUI actions remain server-authoritative.
function neigeGuiRecord(guiManager, player, marker) {
    guiManager.record(player, marker);
    return true;
}
