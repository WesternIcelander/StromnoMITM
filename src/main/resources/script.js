(function() {
    let path = "ws" + top.location.href.substring(4);
    console.log(path);
    let indexOfSlash = path.indexOf("/",6);
    if (indexOfSlash > 0) {
        path = path.substring(0, indexOfSlash + 1);
    }
    console.log(path);
    let heartRateSocket = new WebSocket(path);
    heartRateSocket.onmessage = function(event) {
        document.getElementById("heartrate").innerHTML = event.data;
    }
})();
