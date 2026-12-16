package com.javanibble.accounts;

/**
 * Thrown when a buffer holds a message from another schema or of another type than the codec expects.
 * <p>
 * The generated decoders only check the template id; this exception also covers the schema id and keeps both
 * values as fields, so a test can assert on them (Module 1.3).
 */
public class UnexpectedMessageException extends RuntimeException {

    private final int schemaId;
    private final int templateId;

    public UnexpectedMessageException(int schemaId, int templateId) {
        super("Expected AccountBalance (schemaId=101, templateId=1) but found schemaId=" + schemaId
            + ", templateId=" + templateId);
        this.schemaId = schemaId;
        this.templateId = templateId;
    }

    public int getSchemaId() {
        return schemaId;
    }

    public int getTemplateId() {
        return templateId;
    }
}
