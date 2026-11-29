package com.gdstudio.teleprompter;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLDecoder;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Downloads a script from a Google Sheet (CSV) or Google Doc (plain text) share link. */
public class GoogleImport {

    public static class Result {
        public boolean sheet;
        public String title, text;
    }

    static final String NOT_SHARED = "Google did not allow access to this file.\n\n"
            + "Open it in Google Sheets / Docs → Share → General access → "
            + "\"Anyone with the link\" (Viewer), then try again.";

    /** Runs on a background thread. */
    public static Result fetch(String link) throws Exception {
        String u = link.trim();
        if (!u.startsWith("http")) u = "https://" + u;
        Result r = new Result();
        String url;
        boolean published;
        if (u.contains("/spreadsheets/")) {
            r.sheet = true;
            Matcher m = Pattern.compile("/spreadsheets/d/(e/)?([A-Za-z0-9_-]+)").matcher(u);
            if (!m.find()) throw new Exception("This does not look like a Google Sheet link.");
            Matcher g = Pattern.compile("[#&?]gid=(\\d+)").matcher(u);
            String gid = g.find() ? "&gid=" + g.group(1) : "";
            published = m.group(1) != null;
            url = published
                    ? "https://docs.google.com/spreadsheets/d/e/" + m.group(2) + "/pub?output=csv" + gid
                    : "https://docs.google.com/spreadsheets/d/" + m.group(2) + "/export?format=csv" + gid;
        } else if (u.contains("/document/")) {
            Matcher m = Pattern.compile("/document/d/(e/)?([A-Za-z0-9_-]+)").matcher(u);
            if (!m.find()) throw new Exception("This does not look like a Google Doc link.");
            published = m.group(1) != null;
            url = published
                    ? "https://docs.google.com/document/d/e/" + m.group(2) + "/pub?output=txt"
                    : "https://docs.google.com/document/d/" + m.group(2) + "/export?format=txt";
        } else {
            throw new Exception("Paste a Google Sheets or Google Docs link (docs.google.com/…).");
        }

        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(25000);
        c.setInstanceFollowRedirects(true);
        c.setRequestProperty("User-Agent", "Mozilla/5.0 (Android) GD-Teleprompter");
        int code = c.getResponseCode();
        if (code == 401 || code == 403 || code == 404) throw new Exception(NOT_SHARED);
        if (code >= 400) throw new Exception("Google returned error " + code + ". Try again later.");
        String ct = c.getContentType();
        String disp = c.getHeaderField("Content-Disposition");
        StringBuilder sb = new StringBuilder();
        BufferedReader br = new BufferedReader(new InputStreamReader(c.getInputStream(), "UTF-8"));
        char[] buf = new char[8192];
        int n;
        while ((n = br.read(buf)) > 0) sb.append(buf, 0, n);
        br.close();
        c.disconnect();
        String body = sb.toString().replace("\uFEFF", "").replace("\r\n", "\n");

        boolean html = (ct != null && ct.contains("text/html")) || body.trim().startsWith("<");
        if (html) {
            if (!r.sheet && published && body.contains("<p")) body = htmlToText(body);
            else throw new Exception(NOT_SHARED);
        }
        r.text = body.trim();
        r.title = fileName(disp);
        if (r.title == null || r.title.isEmpty()) r.title = firstLine(r.text, 40);
        return r;
    }

    private static String fileName(String disp) {
        if (disp == null) return null;
        try {
            Matcher m = Pattern.compile("filename\\*=UTF-8''([^;]+)").matcher(disp);
            String n = null;
            if (m.find()) n = URLDecoder.decode(m.group(1), "UTF-8");
            else {
                m = Pattern.compile("filename=\"([^\"]+)\"").matcher(disp);
                if (m.find()) n = m.group(1);
            }
            if (n == null) return null;
            n = n.replaceAll("\\.(txt|csv)$", "");
            return n.trim();
        } catch (Exception e) {
            return null;
        }
    }

    static String firstLine(String t, int max) {
        String f = t == null ? "" : t.trim().split("\n")[0].trim();
        if (f.length() > max) f = f.substring(0, max) + "…";
        return f.isEmpty() ? "Imported" : f;
    }

    private static String htmlToText(String h) {
        h = h.replaceAll("(?is)<(script|style)[^>]*>.*?</\\1>", "");
        h = h.replaceAll("(?i)<br\\s*/?>", "\n").replaceAll("(?i)</(p|div|h\\d|li)>", "\n");
        h = h.replaceAll("<[^>]+>", "");
        h = h.replace("&nbsp;", " ").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
                .replace("&quot;", "\"").replace("&#39;", "'");
        return h.replaceAll("\n{3,}", "\n\n");
    }

    /** Sheet rows → (title, script) pairs. Two columns: A = title, B = script. One column: each cell = a script. */
    public static List<String[]> scripts(String csv) {
        List<List<String>> rows = parseCsv(csv);
        List<String[]> out = new ArrayList<>();
        if (rows.isEmpty()) return out;
        boolean two = false;
        for (List<String> r : rows)
            if (r.size() >= 2 && !r.get(1).trim().isEmpty()) { two = true; break; }
        int start = 0;
        List<String> h = rows.get(0);
        String h0 = h.get(0).trim().toLowerCase();
        String h1 = h.size() > 1 ? h.get(1).trim().toLowerCase() : "";
        if (h0.equals("title") || h0.equals("name") || h0.equals("heading")
                || h1.equals("script") || h1.equals("text") || h1.equals("body") || h1.equals("content")
                || (!two && (h0.equals("script") || h0.equals("text")))) start = 1;
        for (int i = start; i < rows.size(); i++) {
            List<String> r = rows.get(i);
            String t, b;
            if (two) {
                t = r.get(0).trim();
                b = r.size() > 1 ? r.get(1).trim() : "";
                if (b.isEmpty()) continue;
                if (t.isEmpty()) t = firstLine(b, 40);
                if (t.length() > 60) t = t.substring(0, 60) + "…";
            } else {
                b = r.get(0).trim();
                if (b.isEmpty()) continue;
                t = firstLine(b, 40);
            }
            out.add(new String[]{t, b});
        }
        return out;
    }

    static List<List<String>> parseCsv(String s) {
        List<List<String>> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder f = new StringBuilder();
        boolean q = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\r') continue;
            if (q) {
                if (c == '"') {
                    if (i + 1 < s.length() && s.charAt(i + 1) == '"') { f.append('"'); i++; }
                    else q = false;
                } else f.append(c);
            } else if (c == '"') q = true;
            else if (c == ',') { row.add(f.toString()); f.setLength(0); }
            else if (c == '\n') { row.add(f.toString()); f.setLength(0); rows.add(row); row = new ArrayList<>(); }
            else f.append(c);
        }
        if (f.length() > 0 || !row.isEmpty()) { row.add(f.toString()); rows.add(row); }
        return rows;
    }
}
