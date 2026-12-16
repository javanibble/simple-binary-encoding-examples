package com.javanibble.gateway;

import java.nio.charset.Charset;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Deque;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.StringJoiner;

import org.agrona.DirectBuffer;
import uk.co.real_logic.sbe.PrimitiveType;
import uk.co.real_logic.sbe.ir.Encoding;
import uk.co.real_logic.sbe.ir.Signal;
import uk.co.real_logic.sbe.ir.Token;
import uk.co.real_logic.sbe.otf.AbstractTokenListener;
import uk.co.real_logic.sbe.otf.Types;

/**
 * A {@code TokenListener} that writes down every value the on-the-fly decoder reports, as text under a path.
 * <p>
 * It extends {@link AbstractTokenListener}, whose methods all do nothing, and overrides only the callbacks it needs
 * (Module 10.3). Composites and group elements push a name onto a path, so nested values get keys such as
 * {@code amount.mantissa} or {@code splits[0].accountId}. Unknown enum values become {@code UNKNOWN(n)} rather than
 * an exception, because a gateway must be able to show any message it is given.
 */
public final class FieldCollector extends AbstractTokenListener {

    private final Map<String, String> fields = new LinkedHashMap<>();
    private final Deque<String> path = new ArrayDeque<>();
    private int compositeDepth;

    /** Forgets the previous message, so one collector can be reused for every message. */
    public void reset() {
        fields.clear();
        path.clear();
        compositeDepth = 0;
    }

    /** The values seen since the last {@link #reset()}, in the order the decoder reported them. */
    public Map<String, String> fields() {
        return Collections.unmodifiableMap(fields);
    }

    @Override
    public void onEncoding(Token fieldToken, DirectBuffer buffer, int index, Token typeToken, int actingVersion) {
        put(fieldToken.name(), render(typeToken, buffer, index));
    }

    @Override
    public void onEnum(Token fieldToken, DirectBuffer buffer, int index, List<Token> tokens,
                       int beginIndex, int endIndex, int actingVersion) {
        Token enumToken = tokens.get(beginIndex);
        long raw = Types.getLong(buffer, index, enumToken.encoding());
        String value = "UNKNOWN(" + raw + ")";
        for (int i = beginIndex + 1; i < endIndex; i++) {
            Token validValue = tokens.get(i);
            if (validValue.signal() == Signal.VALID_VALUE && validValue.encoding().constValue().longValue() == raw) {
                value = validValue.name();
                break;
            }
        }
        put(nameOf(fieldToken, enumToken), value);
    }

    @Override
    public void onBitSet(Token fieldToken, DirectBuffer buffer, int index, List<Token> tokens,
                         int beginIndex, int endIndex, int actingVersion) {
        Token setToken = tokens.get(beginIndex);
        long raw = Types.getLong(buffer, index, setToken.encoding());
        StringJoiner chosen = new StringJoiner(", ", "[", "]");
        for (int i = beginIndex + 1; i < endIndex; i++) {
            Token choice = tokens.get(i);
            long bit = 1L << choice.encoding().constValue().longValue();
            if (choice.signal() == Signal.CHOICE && (raw & bit) != 0) {
                chosen.add(choice.name());
            }
        }
        put(nameOf(fieldToken, setToken), chosen.toString());
    }

    @Override
    public void onBeginComposite(Token fieldToken, List<Token> tokens, int fromIndex, int toIndex) {
        path.addLast(nameOf(fieldToken, tokens.get(fromIndex)));
        compositeDepth++;
    }

    @Override
    public void onEndComposite(Token fieldToken, List<Token> tokens, int fromIndex, int toIndex) {
        compositeDepth--;
        path.removeLast();
    }

    @Override
    public void onGroupHeader(Token token, int numInGroup) {
        put(token.name() + "[]", Integer.toString(numInGroup));
    }

    @Override
    public void onBeginGroup(Token token, int groupIndex, int numInGroup) {
        path.addLast(token.name() + "[" + groupIndex + "]");
    }

    @Override
    public void onEndGroup(Token token, int groupIndex, int numInGroup) {
        path.removeLast();
    }

    @Override
    public void onVarData(Token fieldToken, DirectBuffer buffer, int index, int length, Token typeToken) {
        byte[] bytes = new byte[length];
        buffer.getBytes(index, bytes);
        String charset = typeToken.encoding().characterEncoding();
        put(fieldToken.name(), charset == null ? HexFormat.of().formatHex(bytes) : new String(bytes, Charset.forName(charset)));
    }

    // Outside a composite the field token holds the field's name; inside one, the member's own token does.
    private String nameOf(Token fieldToken, Token typeToken) {
        return compositeDepth == 0 ? fieldToken.name() : typeToken.name();
    }

    private static String render(Token typeToken, DirectBuffer buffer, int index) {
        Encoding encoding = typeToken.encoding();
        if (typeToken.isConstantEncoding()) {
            return encoding.constValue().toString();  // constants are in the IR, not on the wire
        }
        if (typeToken.arrayLength() > 1 && encoding.primitiveType() == PrimitiveType.CHAR) {
            StringBuilder text = new StringBuilder();
            for (int i = 0; i < typeToken.arrayLength() && buffer.getByte(index + i) != 0; i++) {
                text.append((char) buffer.getByte(index + i));
            }
            return text.toString();
        }
        StringBuilder value = new StringBuilder();
        Types.appendAsString(value, buffer, index, encoding);
        return value.toString();
    }

    private void put(String name, String value) {
        fields.put(path.isEmpty() ? name : String.join(".", path) + "." + name, value);
    }
}
