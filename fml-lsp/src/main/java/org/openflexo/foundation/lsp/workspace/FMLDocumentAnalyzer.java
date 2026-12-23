package org.openflexo.foundation.lsp.workspace;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.eclipse.lsp4j.Diagnostic;
import org.eclipse.lsp4j.DiagnosticSeverity;
import org.eclipse.lsp4j.Range;
import org.openflexo.foundation.fml.ElementImportDeclaration;
import org.openflexo.foundation.fml.FMLCompilationUnit;
import org.openflexo.foundation.fml.FMLValidationModel;
import org.openflexo.foundation.fml.FMLValidationReport;
import org.openflexo.foundation.fml.SemanticAnalysisIssue;
import org.openflexo.foundation.fml.SemanticAnalysisWarning;
import org.openflexo.foundation.fml.parser.FMLCompilationUnitParser;
import org.openflexo.foundation.fml.parser.ParseException;
import org.openflexo.foundation.fml.rm.CompilationUnitResource;
import org.openflexo.foundation.fml.rm.TextUpdate;
import org.openflexo.p2pp.RawSource.RawSourceFragment;
import org.openflexo.pamela.validation.ValidationIssue;

/**
 * Analyses the text of an FML document the way the integrated FML editor does ({@code FMLEditorParser} of openflexo-ui), and turns what it
 * finds into LSP diagnostics (CORE-F-35).
 *
 * <ol>
 * <li>parse the text of the editor buffer;</li>
 * <li>merge the result into the compilation unit of the resource ({@code updateWith}), within a {@link TextUpdate}, then resolve the types
 * and revalidate the bindings;</li>
 * <li>validate the unit.</li>
 * </ol>
 *
 * A syntax error leaves the unit as it was (the parser is all or nothing, CORE-F-29): it is then the only diagnostic, since the positions of
 * the others would refer to another text.
 *
 * Nothing is ever saved. Not thread-safe: called from the model thread of {@link FMLWorkspace} only.
 */
public class FMLDocumentAnalyzer {

	/** The {@code source} of every diagnostic of this server */
	public static final String SOURCE = "fml";

	private final FMLCompilationUnitParser parser = new FMLCompilationUnitParser();

	/** The text each resource was last merged with: a text equal to it is no edition (see {@link TextUpdate}) */
	private final Map<CompilationUnitResource, String> lastMergedText = new HashMap<>();
	/**
	 * One validation report per resource, revalidated at each analysis as the integrated editor does: a report listens to every object
	 * it validates, so a new report at each analysis would leave the listeners of the previous ones behind
	 */
	private final Map<CompilationUnitResource, FMLValidationReport> validationReports = new HashMap<>();

	/**
	 * Record the text the unit of a resource was loaded from, so that analysing that same text does not count as an edition
	 */
	public void setLoadedText(CompilationUnitResource resource, String text) {
		lastMergedText.putIfAbsent(resource, text);
	}

	/**
	 * Release what is kept for a resource whose document was closed: its validation report stops listening to the objects of the unit
	 */
	public void forget(CompilationUnitResource resource) {
		FMLValidationReport report = validationReports.remove(resource);
		if (report != null && report.getRootNode() != null) {
			report.getRootNode().delete();
		}
	}

	/** Release everything kept for a resource that is removed */
	public void release(CompilationUnitResource resource) {
		forget(resource);
		lastMergedText.remove(resource);
	}

	/**
	 * @return true when supplied text is not the one the unit of the resource was last merged with: merging it changes the model, and
	 *         the units that import it may then have other diagnostics (CORE-F-35, phase 2)
	 */
	public boolean isNewText(CompilationUnitResource resource, String text) {
		return !text.equals(lastMergedText.get(resource));
	}

	/**
	 * @return the text the unit of the resource was last merged with (or loaded from), null when unknown
	 */
	public String getMergedText(CompilationUnitResource resource) {
		return lastMergedText.get(resource);
	}

	/**
	 * @return true when the text the unit of the resource was loaded from, or last merged with, is known
	 */
	public boolean knowsText(CompilationUnitResource resource) {
		return lastMergedText.containsKey(resource);
	}

	/**
	 * Analyse a text as the new content of a resource, and return its diagnostics
	 */
	public List<Diagnostic> analyse(CompilationUnitResource resource, String text) throws InterruptedException {
		TextPositions positions = new TextPositions(text);
		try {
			merge(resource, text);
		} catch (ParseException e) {
			List<Diagnostic> syntaxError = new ArrayList<>();
			syntaxError.add(diagnostic(positions.rangeOfToken(e.getLine(), e.getPosition(), e.getLength()), e.getMessage(),
					DiagnosticSeverity.Error));
			return syntaxError;
		}
		return diagnostics(resource, resource.getCompilationUnit(), positions);
	}

	/**
	 * Merge a text into the unit of a resource, through the chain of the editor, without validating it: for the text of the disk, when a
	 * document is closed or its file changed outside the editor (CORE-F-35, phase 2)
	 * 
	 * @throws ParseException
	 *             when the text does not parse: the unit is left as it was, and the resource knows its text does not parse
	 */
	public void merge(CompilationUnitResource resource, String text) throws ParseException {
		FMLCompilationUnit existing = resource.getCompilationUnit();

		FMLCompilationUnit parsed;
		try {
			parsed = parser.parse(text, resource.getFactory(), modelSlotClasses -> resource.updateFMLModelFactory(modelSlotClasses), true);
		} catch (ParseException e) {
			// As the editor does: the resource knows its text does not parse
			resource.setUnparseableContents(text);
			throw e;
		} catch (IOException e) {
			// The text is in memory: no I/O can fail
			throw new IllegalStateException(e);
		}

		resource.setUnparseableContents(null);
		parsed.setResource(resource);
		for (ElementImportDeclaration elementImportDeclaration : parsed.getElementImports()) {
			elementImportDeclaration.clearReferencedObject();
		}

		boolean textUnchanged = text.equals(lastMergedText.get(resource));
		try (TextUpdate textUpdate = new TextUpdate(resource, textUnchanged)) {
			existing.updateWith(parsed);
			existing.getTypingSpace().resolveUnresolvedTypes();
			// The update nullified the resource of the unit (the parsed unit does not know it): set it again
			existing.setResource(resource);
			// Unlike the integrated editor, no manageImports(): it declares in the model what printing the unit would write, and the server never
			// prints it (CORE-F-39)
			existing.revalidateAllBindings();
		}
		lastMergedText.put(resource, text);
	}

	private List<Diagnostic> diagnostics(CompilationUnitResource resource, FMLCompilationUnit unit, TextPositions positions)
			throws InterruptedException {
		// A set: the same issue may be reported by the semantic analysis and by the validation
		Set<Diagnostic> diagnostics = new LinkedHashSet<>();

		if (unit.getPrettyPrintDelegate() != null) {
			for (SemanticAnalysisIssue<?, ?> issue : unit.getPrettyPrintDelegate().getSemanticAnalysisIssues()) {
				diagnostics.add(diagnostic(positions.rangeOfOffset(issue.getOffset(), issue.getLength()), issue.getMessage(),
						DiagnosticSeverity.Error));
			}
			for (SemanticAnalysisWarning warning : unit.getPrettyPrintDelegate().getSemanticAnalysisWarnings()) {
				diagnostics.add(diagnostic(positions.rangeOfOffset(warning.getOffset(), warning.getLength()), warning.getMessage(),
						DiagnosticSeverity.Warning));
			}
		}

		FMLValidationModel validationModel = resource.getServiceManager().getVirtualModelLibrary().getFMLValidationModel();
		FMLValidationReport report = validationReports.get(resource);
		if (report == null) {
			report = (FMLValidationReport) validationModel.validate(unit);
			validationReports.put(resource, report);
		}
		else {
			report.revalidate(unit);
		}
		for (ValidationIssue<?, ?> issue : report.getAllErrors()) {
			diagnostics.add(validationDiagnostic(issue, report, validationModel, positions, DiagnosticSeverity.Error));
		}
		for (ValidationIssue<?, ?> issue : report.getAllWarnings()) {
			diagnostics.add(validationDiagnostic(issue, report, validationModel, positions, DiagnosticSeverity.Warning));
		}
		return new ArrayList<>(diagnostics);
	}

	private static Diagnostic validationDiagnostic(ValidationIssue<?, ?> issue, FMLValidationReport report, FMLValidationModel validationModel,
			TextPositions positions, DiagnosticSeverity severity) {
		RawSourceFragment fragment = report.getFragment(issue);
		Range range = fragment != null ? positions.range(fragment) : positions.startOfText();
		return diagnostic(range, validationModel.localizedIssueMessage(issue), severity);
	}

	private static Diagnostic diagnostic(Range range, String message, DiagnosticSeverity severity) {
		return new Diagnostic(range, message != null ? message : "", severity, SOURCE);
	}
}
