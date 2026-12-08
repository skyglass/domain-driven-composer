package io.github.skyglass.ddc.composer.application.service;

/**
 * A domain field as the developer declared it.
 *
 * @param name         the field's name
 * @param javaType     its Java type, qualified, or a primitive's name
 * @param declaredType the domain type it declares, empty to infer it
 * @param identity     whether it is marked as the aggregate's identity
 */
public record FieldDeclaration(String name, String javaType, String declaredType, boolean identity) {
}
