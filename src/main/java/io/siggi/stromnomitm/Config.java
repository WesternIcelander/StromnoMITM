package io.siggi.stromnomitm;

import java.util.ArrayList;
import java.util.List;

public class Config {
    public int port = 8080;
    public String host = "heartrate.siggi.io";
    public String token = "heartrate";
    public String loginCode = "";
    public List<String> allowedIPs = new ArrayList<>();
}
