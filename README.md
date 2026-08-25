# StromnoMITM

This program MITM attacks the Stromno Apple Watch app so you can send heart rate data directly to your own equipment instead of relying on someone else's server to relay the data to your equipment.  Maybe you want lower latency, or want it to still work when you don't have internet, or you just don't want to give someone else your heartrate data.  Whatever the case may be, StromnoMITM can help!

## What you need:

- A reverse proxy that can handle HTTPS and forward requests to StromnoMITM.
- A Root CA that your iPhone trusts. Generate a root CA and install it on your iPhone. If you're running a modern iOS version, you'll need to manually set the Root CA as trusted too after installing it -- go to the About screen in Settings and look for Certificate Trust Settings at the bottom.
  - Your Apple Watch does not need to trust it as long as your iPhone is nearby and your Apple Watch is connected to it by bluetooth.
  - This is only needed for the initial setup, but be prepared to do it again if the app resets itself for some reason.
  - If you accidentally "logout" of the app, just quit it and restart it again and it should return to its logged in state as long as you don't try to Sign In with a code from the Stromno website.
- A valid certificate signed by your Root CA for api.stromno.com.
- A valid certificate for a domain you control that's signed by a public CA such as LetsEncrypt.  For example, your domain could be heartrate.example.com.
- A DNS server that redirects api.stromno.com to your reverse proxy server mentioned above, that your iPhone is configured to use.
- Configure your maven settings to add `https://repo.siggi.io/` as one of your maven repositories. (Needed to build StromnoMITM)

I won't provide instructions on how to do the above. Once you have the above ready, continue below:

## Getting started with StromnoMITM

Paste the following into a file called `config.json` and make changes as needed:
```json
{
  "port": 8080,
  "host": "heartrate.example.com",
  "token": "changethis!",
  "loginCode": "001337",
  "allowedIPs": ["192.168.1.2", "192.168.0.0/16", "172.16.0.0/12", "10.0.0.0/8"]
}
```

The config options are:
- `port` - the port StromnoMITM listens on. (configure your reverse proxy to connect to this port)
- `host` - the hostname Stromno app will send your heartrate updates to and that clients can receive heartrate info from.
- `token` - the token that will be sent to the Stromno app when it calls the login API. Make this random, don't share it with anyone!
- `loginCode` - an optional login code (typically 6 decimal digits) - if you don't include this, any code will work.
- `allowedIPs` - List of IP addresses or IP ranges in CIDR notation that are allowed to use the login API. If you don't include this, all addresses will be allowed.
  - This ***only*** restricts login API access! It does not block access to the websocket for receiving heart rate data! Keep this in mind if your host is open to the public internet!

Once you've set up the configuration, build:
```sh
mvn package
```
and then run!
```sh
java -jar target/StromnoMITM.jar
```

Now assuming your iPhone is configured to use a DNS server that points api.stromno.com to your reverse proxy server, you should now be able to log into the StromnoMITM from the Stromno app on your watch.  Enter the login code you set in the config file and then Sign In.  Then you can click Connect and it will start sending heart rate data every few seconds.

After the initial Sign In, your watch will now send directly to the host configured in your config file, and a MITM attack is no longer needed to continue doing this as long as you don't Sign In again without MITM.  You can at this point remove the Root CA from your iPhone if you need to for maintaining security of your device.  If you want to revert to using Stromno's original servers, all you need to do is Sign In again *after* you stop redirecting api.stromno.com to your reverse proxy.

You can receive heart rate data by connecting to `wss://yourconfiguredhost/`. The data looks like this:
```json
{
  "data": {
    "interval": 1,
    "heartRate": 91
  },
  "kind": "HEART",
  "timestamp": 1787669872359
}
```
