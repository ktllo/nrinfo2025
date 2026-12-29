package org.leolo.nrinfo.dto.response.admin;

public record UserAttribute(
        int attributeId,
        String attributeName,
        String defaultValue
) {
    public static UserAttribute convertFromModel(
            org.leolo.nrinfo.model.UserAttribute model
    ) {
        return new UserAttribute(
                model.getAttributeId(),
                model.getAttributeName(),
                model.getAttributeValue()
        );
    }
}
