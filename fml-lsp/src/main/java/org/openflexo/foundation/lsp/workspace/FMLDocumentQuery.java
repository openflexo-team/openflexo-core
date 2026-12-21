package org.openflexo.foundation.lsp.workspace;

import java.util.function.Function;

import org.openflexo.foundation.fml.FMLCompilationUnit;
import org.openflexo.foundation.fml.rm.CompilationUnitResource;
import org.openflexo.foundation.fml.parser.FMLObjectNode;

/**
 * What a request about an open document (outline, hover, definition: CORE-F-35, phase 3) works on, in the model thread: the resource,
 * its unit, the root node of the last text merged into it, and the positions of that text. Built by {@link FMLWorkspace#query}, never kept
 * once the request is answered.
 */
public class FMLDocumentQuery {

	private final CompilationUnitResource resource;
	private final FMLCompilationUnit unit;
	private final FMLObjectNode<?, ?, ?> rootNode;
	private final String text;
	private final String bufferText;
	private final TextPositions positions;
	private final Function<CompilationUnitResource, String> textOf;
	private final Function<CompilationUnitResource, String> uriOf;
	private final String uri;

	FMLDocumentQuery(String uri, CompilationUnitResource resource, FMLCompilationUnit unit, FMLObjectNode<?, ?, ?> rootNode, String text,
			String bufferText, Function<CompilationUnitResource, String> textOf, Function<CompilationUnitResource, String> uriOf) {
		this.uri = uri;
		this.uriOf = uriOf;
		this.resource = resource;
		this.unit = unit;
		this.rootNode = rootNode;
		this.text = text;
		this.bufferText = bufferText;
		this.positions = new TextPositions(text);
		this.textOf = textOf;
	}

	/**
	 * @return the text the nodes of another unit refer to: the text last merged into it, or else the text of its file; null when unknown
	 */
	public String textOf(CompilationUnitResource otherResource) {
		return otherResource == resource ? text : textOf.apply(otherResource);
	}

	/**
	 * @return the URI the client knows a unit by: the URI of this document for its own unit, the URI an open document was opened with,
	 *         else the URI of the file; null when the unit has no file
	 */
	public String uriOf(CompilationUnitResource otherResource) {
		return otherResource == resource ? uri : uriOf.apply(otherResource);
	}

	public CompilationUnitResource getResource() {
		return resource;
	}

	public FMLCompilationUnit getUnit() {
		return unit;
	}

	/** The node of the unit, for the text it was last merged with */
	public FMLObjectNode<?, ?, ?> getRootNode() {
		return rootNode;
	}

	/** The text the unit was last merged with: the positions of the nodes refer to it */
	public String getText() {
		return text;
	}

	/**
	 * The text of the buffer of the editor, which is {@link #getText()} unless it was edited since: a text that does not parse leaves the unit
	 * at the last text that did. Only a request that is made while the text is being typed (completion) reads it.
	 */
	public String getBufferText() {
		return bufferText;
	}

	public TextPositions getPositions() {
		return positions;
	}
}
