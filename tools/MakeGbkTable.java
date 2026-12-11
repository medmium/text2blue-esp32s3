// Regenerate with: java tools/MakeGbkTable.java > include/gbk_table.inc
import java.nio.*;
import java.nio.charset.*;
public class MakeGbkTable {
  public static void main(String[] args) {
    CharsetDecoder d = Charset.forName("GBK").newDecoder();
    for (int a=0x81;a<=0xfe;a++){
      for (int b=0x40;b<=0xfe;b++) if (b!=0x7f) {
        int cp=0;
        try {
          CharBuffer c=d.decode(ByteBuffer.wrap(new byte[]{(byte)a,(byte)b}));
          if (c.length()==1) cp=c.get(0);
        } catch (CharacterCodingException ignored) {}
        System.out.printf("0x%04x,",cp);
      }
      System.out.println();
    }
  }
}
