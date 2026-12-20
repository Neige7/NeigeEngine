// Neige Engine loads this file into the bundled client-side Nashorn engine.
function neigeClientRecord(client, marker) {
    return client.record(marker);
}

function neigeClientSetVariable(client, key, value) {
    return client.setVariable(key, value);
}

function neigeClientSetChecked(client, componentId, checked) {
    return client.setChecked(componentId, checked);
}

// Server-backed request/response bridge.  The returned Java CompletableFuture
// is intentionally exposed to Nashorn so callers can use .then(function (...) {}).
function post(channel, input) {
    var promise = client.post(channel, input || {});
    return {
        then: function(handler) {
            return promise.callback(handler);
        }
    };
}
