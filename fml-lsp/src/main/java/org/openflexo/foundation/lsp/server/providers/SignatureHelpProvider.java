package org.openflexo.foundation.lsp.server.providers;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import org.eclipse.lsp4j.MarkupContent;
import org.eclipse.lsp4j.MarkupKind;
import org.eclipse.lsp4j.ParameterInformation;
import org.eclipse.lsp4j.SignatureHelp;
import org.eclipse.lsp4j.SignatureHelpParams;
import org.eclipse.lsp4j.SignatureInformation;
import org.openflexo.foundation.fml.completion.CancellationToken;
import org.openflexo.foundation.fml.completion.CompletionRequest;
import org.openflexo.foundation.fml.completion.FMLCompletionEngine;
import org.openflexo.foundation.fml.completion.Trigger;
import org.openflexo.foundation.lsp.completion.BufferPositions;
import org.openflexo.foundation.lsp.workspace.FMLWorkspace;

/**
 * Signature help of the language server (CORE-F-42): what the call whose arguments the caret is in could be calling, and the argument the
 * caret is in. Answered by the completion engine, in the model thread, from the unit as last merged and the buffer the client saw.
 */
public class SignatureHelpProvider {

	private final FMLWorkspace workspace;
	private final FMLCompletionEngine engine = FMLCompletionEngine.withRegisteredContributors();

	/** @param workspace the view of the FML resources; null when the server does not analyse FML (no help then) */
	public SignatureHelpProvider(FMLWorkspace workspace) {
		this.workspace = workspace;
	}

	/** @return the help, or null when the caret is not in the arguments of a call that resolves */
	public CompletableFuture<SignatureHelp> provide(SignatureHelpParams params, Map<String, String> documents) {
		if (workspace == null) {
			return CompletableFuture.completedFuture(null);
		}
		String openText = documents.get(params.getTextDocument().getUri());
		return workspace.queryForCompletion(params.getTextDocument().getUri(), query -> {
			String buffer = openText != null ? openText : query.getBufferText();
			int offset = BufferPositions.offsetOf(buffer, params.getPosition());
			org.openflexo.foundation.fml.completion.SignatureHelp help = engine
					.signatureHelp(new CompletionRequest(query.getUnit(), buffer, offset, Trigger.INVOKED, CancellationToken.NONE));
			return help != null ? convert(help) : null;
		});
	}

	/** In the model thread: the documentation is read from the model */
	static SignatureHelp convert(org.openflexo.foundation.fml.completion.SignatureHelp help) {
		List<SignatureInformation> signatures = new ArrayList<>();
		for (org.openflexo.foundation.fml.completion.SignatureHelp.Signature signature : help.signatures()) {
			SignatureInformation information = new SignatureInformation(signature.label());
			List<ParameterInformation> parameters = new ArrayList<>();
			signature.parameters().forEach(p -> parameters.add(new ParameterInformation(p)));
			information.setParameters(parameters);
			String documentation = signature.documentation() != null ? signature.documentation().get() : null;
			if (documentation != null && !documentation.isBlank()) {
				information.setDocumentation(new MarkupContent(MarkupKind.MARKDOWN, documentation));
			}
			signatures.add(information);
		}
		return new SignatureHelp(signatures, help.activeSignature(), help.activeParameter());
	}
}
