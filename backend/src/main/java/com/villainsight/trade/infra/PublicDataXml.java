package com.villainsight.trade.infra;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * 공공데이터포털 공통 XML 응답(response/header/body/items/item) 파서.
 */
public final class PublicDataXml {

    private PublicDataXml() {
    }

    public record Page(List<Map<String, String>> items, int totalCount) {
    }

    public static Page parse(String xml) {
        Document doc = toDocument(xml);
        Element root = doc.getDocumentElement();
        if ("OpenAPI_ServiceResponse".equals(root.getNodeName())) {
            throw new PublicDataApiException(text(root, "returnReasonCode") + " " + text(root, "returnAuthMsg"));
        }
        String resultCode = text(root, "resultCode");
        if (!resultCode.isEmpty() && !resultCode.equals("000") && !resultCode.equals("00")) {
            throw new PublicDataApiException(resultCode + " " + text(root, "resultMsg"));
        }
        List<Map<String, String>> items = new ArrayList<>();
        NodeList itemNodes = doc.getElementsByTagName("item");
        for (int i = 0; i < itemNodes.getLength(); i++) {
            Map<String, String> fields = new HashMap<>();
            NodeList children = itemNodes.item(i).getChildNodes();
            for (int j = 0; j < children.getLength(); j++) {
                Node c = children.item(j);
                if (c.getNodeType() == Node.ELEMENT_NODE) {
                    fields.put(c.getNodeName(), c.getTextContent().trim());
                }
            }
            items.add(fields);
        }
        String total = text(root, "totalCount");
        return new Page(items, total.isEmpty() ? items.size() : Integer.parseInt(total));
    }

    private static Document toDocument(String xml) {
        try {
            DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
            f.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            DocumentBuilder b = f.newDocumentBuilder();
            return b.parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new PublicDataApiException("XML 파싱 실패: " + e.getMessage());
        }
    }

    private static String text(Element root, String tag) {
        NodeList nodes = root.getElementsByTagName(tag);
        return nodes.getLength() == 0 ? "" : nodes.item(0).getTextContent().trim();
    }
}
