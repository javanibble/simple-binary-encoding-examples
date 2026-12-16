package com.javanibble.identity;

/**
 * Thrown when a buffer holds a message this codec cannot decode: another schema, or a template id it does not
 * know (Module 6.2). The ids are kept as fields so a caller can log or count them.
 */
public class UnknownMessageException extends RuntimeException {

    private final int schemaId;
    private final int templateId;

    public UnknownMessageException(int schemaId, int templateId) {
        super("Unknown message: schemaId=" + schemaId + ", templateId=" + templateId);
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
