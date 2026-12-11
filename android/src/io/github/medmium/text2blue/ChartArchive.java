package io.github.medmium.text2blue;

import android.util.JsonReader;
import android.util.JsonToken;
import android.util.JsonWriter;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** A flat preorder sequence preserves deep template trees without recursive JSON parsers. */
final class ChartArchive {
    private static final String FORMAT = "text2blue.templates.v1";
    static final int MAX_ITEMS = 20000;
    private static final int MAX_BYTES = 8 * 1024 * 1024;

    static final class Item {
        final int depth;
        final String title, body;
        Item(int depth, String title, String body) {
            this.depth = depth;
            this.title = title;
            this.body = body;
        }
    }

    static byte[] encode(List<Item> items) throws IOException {
        if (items.isEmpty() || items.size() > MAX_ITEMS) throw new IOException("请选择 1 至 20000 个条目");
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (JsonWriter writer = new JsonWriter(new OutputStreamWriter(bytes, StandardCharsets.UTF_8))) {
            writer.beginObject().name("format").value(FORMAT).name("items").beginArray();
            for (Item item : items) {
                writer.beginObject().name("depth").value(item.depth).name("title").value(item.title)
                    .name("body").value(item.body).endObject();
                checkSize(bytes.size());
            }
            writer.endArray().endObject();
        }
        checkSize(bytes.size());
        return bytes.toByteArray();
    }

    static void checkSize(long bytes) throws IOException {
        if (bytes > MAX_BYTES) throw new IOException("单个模板文件上限为 8 MiB");
    }

    static List<Item> read(InputStream source) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int n;
        while ((n = source.read(buffer)) != -1) {
            checkSize(bytes.size() + n);
            bytes.write(buffer, 0, n);
        }
        try (JsonReader reader = new JsonReader(new InputStreamReader(
                new ByteArrayInputStream(bytes.toByteArray()), StandardCharsets.UTF_8.newDecoder()))) {
            String format = null;
            List<Item> items = null;
            reader.beginObject();
            while (reader.hasNext()) {
                String key = reader.nextName();
                if ("format".equals(key) && format == null) format = string(reader);
                else if ("items".equals(key) && items == null) items = readItems(reader);
                else throw invalid();
            }
            reader.endObject();
            if (!FORMAT.equals(format) || items == null || items.isEmpty() || reader.peek() != JsonToken.END_DOCUMENT)
                throw invalid();
            return items;
        } catch (IllegalStateException | IllegalArgumentException e) {
            throw invalid();
        }
    }

    private static List<Item> readItems(JsonReader reader) throws IOException {
        ArrayList<Item> items = new ArrayList<Item>();
        int previous = -1;
        reader.beginArray();
        while (reader.hasNext()) {
            if (items.size() == MAX_ITEMS) throw new IOException("单个文件最多支持 20000 个条目");
            Integer depth = null;
            String title = null, body = null;
            reader.beginObject();
            while (reader.hasNext()) {
                String key = reader.nextName();
                if ("depth".equals(key) && depth == null && reader.peek() == JsonToken.NUMBER) depth = reader.nextInt();
                else if ("title".equals(key) && title == null) title = ChartStore.name(string(reader));
                else if ("body".equals(key) && body == null) body = string(reader);
                else throw invalid();
            }
            reader.endObject();
            if (depth == null || depth < 0 || depth > previous + 1 || title == null || body == null) throw invalid();
            items.add(new Item(depth, title, body));
            previous = depth;
        }
        reader.endArray();
        return items;
    }

    private static String string(JsonReader reader) throws IOException {
        if (reader.peek() != JsonToken.STRING) throw invalid();
        return reader.nextString();
    }
    private static IOException invalid() { return new IOException("模板文件格式或目录层级无效"); }
}
