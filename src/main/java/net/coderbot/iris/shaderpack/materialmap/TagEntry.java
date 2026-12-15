package net.coderbot.iris.shaderpack.materialmap;

import java.util.Map;

/** All blocks with a tag, written as %namespace:tag in block.properties. */
public final class TagEntry implements Entry {
	private final NamespacedId id;
	private final Map<String, String> propertyPredicates;

	public TagEntry(NamespacedId id, Map<String, String> propertyPredicates) {
		this.id = id;
		this.propertyPredicates = propertyPredicates;
	}

	public NamespacedId id() {
		return id;
	}

	public Map<String, String> propertyPredicates() {
		return propertyPredicates;
	}

}
