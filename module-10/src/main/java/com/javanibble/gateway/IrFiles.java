package com.javanibble.gateway;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.file.Path;
import java.util.Objects;

import uk.co.real_logic.sbe.ir.Ir;
import uk.co.real_logic.sbe.ir.IrDecoder;
import uk.co.real_logic.sbe.ir.IrEncoder;

/**
 * Saves and loads an {@link Ir} in SBE's own binary format, the serialized IR ({@code .sbeir}).
 * <p>
 * Serialized IR is itself an SBE message, so a gateway can ship it next to the data and skip XML parsing at start-up
 * (Module 10.2). Files, buffers and classpath resources are all supported so the lessons can show each form.
 */
public final class IrFiles {

    private static final int MAX_IR_BYTES = 64 * 1024;

    private IrFiles() {
    }

    /** Writes the IR to a file and returns the number of bytes written. */
    public static int write(Ir ir, Path file) {
        Objects.requireNonNull(ir, "ir");
        Objects.requireNonNull(file, "file");
        try (IrEncoder encoder = new IrEncoder(file.toString(), ir)) {
            return encoder.encode();
        }
    }

    /** Reads an IR file. The decoder memory-maps the file rather than copying it. */
    public static Ir read(Path file) {
        Objects.requireNonNull(file, "file");
        try (IrDecoder decoder = new IrDecoder(file.toString())) {
            return decoder.decode();
        } catch (RuntimeException ex) {
            throw new SchemaException("Invalid IR file: " + file.getFileName(), ex);
        }
    }

    /** Encodes the IR into a buffer whose limit is the encoded length. */
    public static ByteBuffer toBuffer(Ir ir) {
        Objects.requireNonNull(ir, "ir");
        ByteBuffer buffer = ByteBuffer.allocateDirect(MAX_IR_BYTES);
        try (IrEncoder encoder = new IrEncoder(buffer, ir)) {
            buffer.limit(encoder.encode());
        }
        return buffer;
    }

    /** Decodes an IR from a buffer, from offset zero up to its limit. */
    public static Ir fromBuffer(ByteBuffer buffer) {
        Objects.requireNonNull(buffer, "buffer");
        try (IrDecoder decoder = new IrDecoder(buffer)) {
            return decoder.decode();
        } catch (RuntimeException ex) {
            throw new SchemaException("Invalid IR buffer", ex);
        }
    }

    /** Loads serialized IR from the classpath, such as {@link SchemaLoader#GATEWAY_IR}. */
    public static Ir fromClasspath(String resource) {
        Objects.requireNonNull(resource, "resource");
        try (InputStream in = IrFiles.class.getClassLoader().getResourceAsStream(resource)) {
            if (in == null) {
                throw new SchemaException("No IR on the classpath: " + resource, null);
            }
            byte[] bytes = in.readAllBytes();
            return fromBuffer(ByteBuffer.allocateDirect(bytes.length).put(bytes).flip());
        } catch (IOException ex) {
            throw new SchemaException("Cannot read " + resource, ex);
        }
    }
}
