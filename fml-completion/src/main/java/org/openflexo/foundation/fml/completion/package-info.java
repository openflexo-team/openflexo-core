/**
 * The FML completion engine (CORE-F-42): given a text and a caret offset, what can be written there.
 *
 * <p>
 * The engine knows neither Swing, nor RSyntaxTextArea, nor lsp4j. A front end (the language server, the integrated editor) builds a
 * {@link org.openflexo.foundation.fml.completion.CompletionRequest}, calls
 * {@link org.openflexo.foundation.fml.completion.FMLCompletionEngine#complete}, and maps the neutral
 * {@link org.openflexo.foundation.fml.completion.FMLCompletion}s to its own items. What can be proposed is written in
 * {@link org.openflexo.foundation.fml.completion.CompletionContributor}s, each bound to the {@link org.openflexo.foundation.fml.completion.Site}s
 * it serves.
 * </p>
 */
package org.openflexo.foundation.fml.completion;
