package com.gdstudio.teleprompter;

import android.app.Activity;
import android.content.ClipData;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import android.text.Layout;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.style.AbsoluteSizeSpan;
import android.text.style.StyleSpan;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;

/** Share a script as plain text (WhatsApp, Telegram…) or as a PDF file. */
public class Share {

    static void text(Activity a, Store.Script s) {
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType("text/plain");
        i.putExtra(Intent.EXTRA_SUBJECT, s.title);
        i.putExtra(Intent.EXTRA_TEXT, s.title + "\n\n" + (s.text == null ? "" : s.text));
        start(a, i);
    }

    static void pdf(Activity a, Store.Script s) {
        try {
            File f = makePdf(a, s);
            Uri u = ShareProvider.uri(f);
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType("application/pdf");
            i.putExtra(Intent.EXTRA_STREAM, u);
            i.putExtra(Intent.EXTRA_SUBJECT, s.title);
            i.setClipData(ClipData.newRawUri(s.title, u));
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            start(a, i);
        } catch (Exception e) {
            Toast.makeText(a, "Could not make PDF", Toast.LENGTH_SHORT).show();
        }
    }

    private static void start(Activity a, Intent i) {
        try {
            Intent ch = Intent.createChooser(i, "Share script");
            ch.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            a.startActivity(ch);
        } catch (Exception e) {
            Toast.makeText(a, "No app found to share with", Toast.LENGTH_SHORT).show();
        }
    }

    @SuppressWarnings("deprecation")
    static File makePdf(Activity a, Store.Script s) throws Exception {
        final int W = 595, H = 842, M = 50;        // A4 in points
        final int cw = W - 2 * M, ch = H - 2 * M - 16;
        String title = s.title == null || s.title.isEmpty() ? "Script" : s.title;

        SpannableStringBuilder sb = new SpannableStringBuilder(title);
        sb.setSpan(new StyleSpan(Typeface.BOLD), 0, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        sb.setSpan(new AbsoluteSizeSpan(20), 0, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        sb.append("\n\n").append(s.text == null ? "" : s.text);

        TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        tp.setTextSize(13);
        tp.setColor(Color.BLACK);
        StaticLayout L = new StaticLayout(sb, tp, cw, Layout.Alignment.ALIGN_NORMAL, 1.3f, 0f, false);

        Paint fp = new Paint(Paint.ANTI_ALIAS_FLAG);
        fp.setTextSize(9);
        fp.setColor(Color.GRAY);

        PdfDocument doc = new PdfDocument();
        int line = 0, n = L.getLineCount(), page = 1;
        while (line < n) {
            int top = L.getLineTop(line);
            int end = line;
            while (end < n && L.getLineBottom(end) - top <= ch) end++;
            if (end == line) end = line + 1;
            PdfDocument.Page p = doc.startPage(new PdfDocument.PageInfo.Builder(W, H, page).create());
            Canvas cv = p.getCanvas();
            cv.save();
            cv.translate(M, M);
            cv.clipRect(0, 0, cw, L.getLineTop(end) - top);
            cv.translate(0, -top);
            L.draw(cv);
            cv.restore();
            cv.drawText("GD Teleprompter  •  " + title + "  •  page " + page, M, H - M / 2f, fp);
            doc.finishPage(p);
            line = end;
            page++;
        }

        File dir = ShareProvider.dir(a);
        File[] old = dir.listFiles();
        if (old != null) for (File o : old) o.delete();
        String name = title.replaceAll("[\\\\/:*?\"<>|\\n\\r]", "_").trim();
        if (name.length() > 50) name = name.substring(0, 50);
        File f = new File(dir, (name.isEmpty() ? "Script" : name) + ".pdf");
        FileOutputStream out = new FileOutputStream(f);
        doc.writeTo(out);
        out.close();
        doc.close();
        return f;
    }
}
