package org.openflexo.foundation.fml.completion;

/** An edit that comes with a proposal elsewhere than at the caret: an import added at the top of the unit */
public record TextEdit(TextRange range, String newText) {
}
