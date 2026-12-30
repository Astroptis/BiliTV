package com.astroptis.bilitv.danmaku;

import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/** 解析 x/v1/dm/list.so 的 XML：<d p="time,mode,size,color,...">text</d>。 */
public final class DanmakuParser {
    public static List<DanmakuItem> parse(String xml) {
        List<DanmakuItem> out = new ArrayList<>();
        if (xml == null || xml.isEmpty()) return out;
        try {
            DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
            f.setExpandEntityReferences(false);
            DocumentBuilder b = f.newDocumentBuilder();
            Document doc = b.parse(new ByteArrayInputStream(
                    xml.getBytes(java.nio.charset.Charset.forName("UTF-8"))));
            NodeList nodes = doc.getElementsByTagName("d");
            for (int i = 0; i < nodes.getLength(); i++) {
                Node n = nodes.item(i);
                if (n.getNodeType() != Node.ELEMENT_NODE) continue;
                Element el = (Element) n;
                String p = el.getAttribute("p");
                if (p == null || p.isEmpty()) continue;
                String[] parts = p.split(",");
                if (parts.length < 4) continue;
                long timeMs = (long) (Double.parseDouble(parts[0]) * 1000);
                int mode = Integer.parseInt(parts[1]);
                int color = Integer.parseInt(parts[3]);
                String text = el.getTextContent();
                if (text == null) continue;
                text = text.trim();
                if (text.isEmpty()) continue;
                out.add(new DanmakuItem(timeMs, mode, color, text));
            }
        } catch (Exception ignored) {
            // 返回已解析的部分；损坏 XML 不崩溃
        }
        Collections.sort(out, new Comparator<DanmakuItem>() {
            @Override public int compare(DanmakuItem a, DanmakuItem b) {
                return Long.compare(a.timeMs, b.timeMs);
            }
        });
        return out;
    }

    private DanmakuParser() {}
}
