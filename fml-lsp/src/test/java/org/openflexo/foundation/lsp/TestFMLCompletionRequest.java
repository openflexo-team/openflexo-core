package org.openflexo.foundation.lsp;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.PipedInputStream;
import java.io.PipedOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import org.eclipse.lsp4j.CompletionItem;
import org.eclipse.lsp4j.CompletionOptions;
import org.eclipse.lsp4j.InitializeResult;
import org.eclipse.lsp4j.CompletionItemKind;
import org.eclipse.lsp4j.CompletionList;
import org.eclipse.lsp4j.CompletionParams;
import org.eclipse.lsp4j.DefinitionParams;
import org.eclipse.lsp4j.DidChangeTextDocumentParams;
import org.eclipse.lsp4j.DidOpenTextDocumentParams;
import org.eclipse.lsp4j.DocumentSymbol;
import org.eclipse.lsp4j.DocumentSymbolParams;
import org.eclipse.lsp4j.Hover;
import org.eclipse.lsp4j.HoverParams;
import org.eclipse.lsp4j.InitializeParams;
import org.eclipse.lsp4j.InsertTextFormat;
import org.eclipse.lsp4j.Location;
import org.eclipse.lsp4j.MessageActionItem;
import org.eclipse.lsp4j.MessageParams;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.PublishDiagnosticsParams;
import org.eclipse.lsp4j.Range;
import org.eclipse.lsp4j.ShowMessageRequestParams;
import org.eclipse.lsp4j.SymbolInformation;
import org.eclipse.lsp4j.SymbolKind;
import org.eclipse.lsp4j.TextDocumentContentChangeEvent;
import org.eclipse.lsp4j.TextDocumentIdentifier;
import org.eclipse.lsp4j.TextDocumentItem;
import org.eclipse.lsp4j.VersionedTextDocumentIdentifier;
import org.eclipse.lsp4j.WorkspaceFolder;
import org.eclipse.lsp4j.jsonrpc.Launcher;
import org.eclipse.lsp4j.jsonrpc.messages.Either;
import org.eclipse.lsp4j.launch.LSPLauncher;
import org.eclipse.lsp4j.services.LanguageClient;
import org.eclipse.lsp4j.services.LanguageServer;
import org.junit.BeforeClass;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.openflexo.foundation.fml.FMLCompilationUnit;
import org.openflexo.foundation.lsp.workspace.FMLWorkspace;

/**
 * CORE-F-42: completion through the protocol, from the engine of {@code fml-completion}. The buffer is edited the way an editor does while
 * the user types: a text that does not parse, completed from the unit of the last text that did.
 */
public class TestFMLCompletionRequest {

	private static final String B_URI = "http://openflexo.org/test/lsp/completion/B.fml";
	static final String B_TEXT = "@URI(\"" + B_URI + "\")\n@Version(\"0.1\")\nmodel B {\n  concept Item {\n    @Description(\"How many items\")\n    int count;\n    String label;\n"
			+ "    public int twice() {\n      return count * 2;\n    }\n    public String describe(String prefix, int times) {\n      return prefix;\n    }\n  }\n}\n";
	static final String A_HEAD = "use org.openflexo.foundation.fml.rt.FMLRTModelSlot as FMLRT;\n\nimport [\"" + B_URI + "\"];\n\n"
			+ "@URI(\"http://openflexo.org/test/lsp/completion/A.fml\")\n@Version(\"0.1\")\nmodel A {\n  Item item with ConceptInstance();\n"
			+ "  int total;\n  public int compute() {\n";
	static final String A_TAIL = "  }\n}\n";
	static final String A_TEXT = A_HEAD + "    return item.twice();\n" + A_TAIL;

	/** A class written with its qualified name, which no import declares */
	private static final String Q_HEAD = "@URI(\"http://openflexo.org/test/lsp/completion/Q.fml\")\n@Version(\"0.1\")\nmodel Q {\n"
			+ "  java.util.ArrayList<String> kept;\n  concept Part {\n  }\n  Part part with ConceptInstance();\n  public void fill() {\n";
	private static final String Q_TEXT = Q_HEAD + "    kept = null;\n  }\n}\n";

	private static FMLWorkspace workspace;
	private static String qUri;
	private static String addedUri;
	private static String brokenUri;
	private static String aUri;
	private static LanguageServer remote;
	private static int version = 1;
	private static final LinkedBlockingQueue<PublishDiagnosticsParams> published = new LinkedBlockingQueue<>();

	@BeforeClass
	public static void startServer() throws Exception {
		Path workspaceDir = Files.createTempDirectory("fml-lsp-completion");
		aUri = write(workspaceDir.toFile(), "A", A_TEXT).toURI().toString();
		String bUri = write(workspaceDir.toFile(), "B", B_TEXT).toURI().toString();

		qUri = write(workspaceDir.toFile(), "Q", Q_TEXT).toURI().toString();
		addedUri = write(workspaceDir.toFile(), "Added", Q_TEXT.replace("Q", "Added")).toURI().toString();
		brokenUri = write(workspaceDir.toFile(), "Broken", Q_TEXT.replace("Q", "Broken")).toURI().toString();

		PipedInputStream serverIn = new PipedInputStream();
		PipedOutputStream clientOut = new PipedOutputStream(serverIn);
		PipedInputStream clientIn = new PipedInputStream();
		PipedOutputStream serverOut = new PipedOutputStream(clientIn);
		LSPService service = FMLLanguageServerLauncher.startStandaloneServer(LSPTransport.stdio(serverIn, serverOut), 0);
		workspace = service.getWorkspace();
		Launcher<LanguageServer> clientLauncher = LSPLauncher.createClientLauncher(new RecordingClient(), clientIn, clientOut);
		remote = clientLauncher.getRemoteProxy();
		clientLauncher.startListening();
		InitializeParams params = new InitializeParams();
		params.setWorkspaceFolders(Collections.singletonList(new WorkspaceFolder(workspaceDir.toUri().toString(), "workspace")));
		InitializeResult initialized = remote.initialize(params).get(10, TimeUnit.SECONDS);
		CompletionOptions options = initialized.getCapabilities().getCompletionProvider();
		assertTrue(options.getTriggerCharacters().contains("."));
		assertTrue(options.getTriggerCharacters().contains("@"));
		assertTrue(options.getResolveProvider());
		assertEquals(List.of("(", ","), initialized.getCapabilities().getSignatureHelpProvider().getTriggerCharacters());
		workspace.waitLoaded(60, TimeUnit.SECONDS);
		remote.getTextDocumentService().didOpen(new DidOpenTextDocumentParams(new TextDocumentItem(bUri, "fml", 1, B_TEXT)));
		remote.getTextDocumentService().didOpen(new DidOpenTextDocumentParams(new TextDocumentItem(aUri, "fml", 1, A_TEXT)));
		remote.getTextDocumentService().didOpen(new DidOpenTextDocumentParams(new TextDocumentItem(qUri, "fml", 1, Q_TEXT)));
	}

	private static File write(File workspaceDir, String name, String text) throws Exception {
		File dir = new File(workspaceDir, name + ".fml");
		dir.mkdirs();
		File file = new File(dir, name + ".fml");
		Files.write(file.toPath(), text.getBytes(StandardCharsets.UTF_8));
		return file;
	}

	/** The text of A with the statements of compute() replaced, as the editor sends it while typing */
	private static void type(String statements) {
		TextDocumentContentChangeEvent change = new TextDocumentContentChangeEvent(A_HEAD + statements + A_TAIL);
		remote.getTextDocumentService()
				.didChange(new DidChangeTextDocumentParams(new VersionedTextDocumentIdentifier(aUri, ++version), List.of(change)));
	}

	/** Completes at the caret of {@code statements}, written in the body of compute() */
	private static List<CompletionItem> completeAfterTyping(String statementsWithCaret) throws Exception {
		type(statementsWithCaret.replace("|", ""));
		int before = statementsWithCaret.indexOf('|');
		String upToCaret = statementsWithCaret.substring(0, before);
		int line = A_HEAD.split("\n", -1).length - 1 + (int) upToCaret.chars().filter(c -> c == '\n').count();
		int character = upToCaret.length() - (upToCaret.lastIndexOf('\n') + 1);
		return complete(aUri, line, character);
	}

	private static List<CompletionItem> complete(String uri, int line, int character) throws Exception {
		Either<List<CompletionItem>, CompletionList> answer = remote.getTextDocumentService()
				.completion(new CompletionParams(new TextDocumentIdentifier(uri), new Position(line, character))).get(60, TimeUnit.SECONDS);
		return answer.isLeft() ? answer.getLeft() : answer.getRight().getItems();
	}

	private static List<String> labels(List<CompletionItem> items) {
		return items.stream().map(CompletionItem::getLabel).collect(Collectors.toList());
	}

	private static CompletionItem find(List<CompletionItem> items, String label) {
		return items.stream().filter(i -> i.getLabel().equals(label)).findFirst().orElse(null);
	}

	@Test
	public void membersAfterADotOnATextThatDoesNotParse() throws Exception {
		List<CompletionItem> items = completeAfterTyping("    return item.|\n");
		assertTrue(labels(items).toString(), labels(items).containsAll(List.of("count", "label", "twice", "describe")));
		CompletionItem count = find(items, "count");
		assertEquals(CompletionItemKind.Property, count.getKind());
		assertEquals("int", count.getDetail());
		CompletionItem describe = find(items, "describe");
		assertEquals(CompletionItemKind.Method, describe.getKind());
		assertEquals("(String prefix, int times) : String", describe.getDetail());
		// A call is a snippet: the arguments are places to fill in, the caret ends after the closing parenthesis
		assertEquals(InsertTextFormat.Snippet, describe.getInsertTextFormat());
		assertEquals("describe(${1:prefix}, ${2:times})$0", describe.getTextEdit().getNewText());
		assertEquals(InsertTextFormat.PlainText, count.getInsertTextFormat());
		assertEquals("count", count.getTextEdit().getNewText());
		// The edit is at the caret: nothing typed after the dot
		int caretLine = A_HEAD.split("\n", -1).length - 1;
		assertEquals(new Range(new Position(caretLine, 16), new Position(caretLine, 16)), count.getTextEdit().getRange());
		// The answer is ordered: the protocol sorts by sortText
		List<String> sortTexts = items.stream().map(CompletionItem::getSortText).collect(Collectors.toList());
		assertEquals(sortTexts.stream().sorted().collect(Collectors.toList()), sortTexts);
		assertEquals(sortTexts.size(), sortTexts.stream().distinct().count());
	}

	@Test
	public void theTypedPrefixIsReplaced() throws Exception {
		List<CompletionItem> items = completeAfterTyping("    return item.tw|\n");
		assertEquals(List.of("twice"), labels(items));
		int caretLine = A_HEAD.split("\n", -1).length - 1;
		assertEquals(new Range(new Position(caretLine, 16), new Position(caretLine, 18)), items.get(0).getTextEdit().getRange());
	}

	@Test
	public void keywordsOfTheStatementTheCaretIsIn() throws Exception {
		List<CompletionItem> items = completeAfterTyping("    |\n");
		assertTrue(labels(items).toString(), labels(items).containsAll(List.of("if", "while", "return", "select")));
		assertFalse(labels(items).contains("concept"));
		assertEquals(CompletionItemKind.Keyword, items.stream().filter(i -> i.getLabel().equals("if") && i.getKind() == CompletionItemKind.Keyword).findFirst().get().getKind());
		assertFalse(labels(items).contains("else"));
	}

	@Test
	public void theNamesThatBeginAPathAreProposedWithTheKeywords() throws Exception {
		List<CompletionItem> items = completeAfterTyping("    |\n");
		assertTrue(labels(items).toString(), labels(items).containsAll(List.of("total", "item", "this")));
		CompletionItem total = find(items, "total");
		assertEquals(CompletionItemKind.Variable, total.getKind());
		assertEquals("int", total.getDetail());
		// The names of the unit come before the keywords
		assertTrue(total.getSortText().compareTo(find(items, "if").getSortText()) < 0);
		// Still resolved, but the arguments are written by their name: shown struck out, after the others
		CompletionItem parameters = find(items, "parameters");
		assertEquals(Boolean.TRUE, parameters.getDeprecated());
		assertTrue(total.getSortText().compareTo(parameters.getSortText()) < 0);
		// A behaviour of the same instance is called on this: not proposed bare
		assertFalse(labels(items).contains("compute"));
	}

	@Test
	public void typesWhereATypeIsWritten() throws Exception {
		// The arguments of a behaviour: a type, the concept of an imported unit included
		String typed = A_TEXT.replace("  int total;\n", "  int total;\n  public int sub(|\n");
		int caret = typed.indexOf('|');
		String text = typed.replace("|", "");
		remote.getTextDocumentService().didChange(new DidChangeTextDocumentParams(new VersionedTextDocumentIdentifier(aUri, ++version),
				List.of(new TextDocumentContentChangeEvent(text))));
		String upTo = text.substring(0, caret);
		List<CompletionItem> items = complete(aUri, (int) upTo.chars().filter(c -> c == '\n').count(), caret - (upTo.lastIndexOf('\n') + 1));
		assertTrue(labels(items).toString(), labels(items).containsAll(List.of("Item", "A", "int", "String")));
		assertEquals(CompletionItemKind.Class, find(items, "Item").getKind());
		assertEquals("B$Item", find(items, "Item").getDetail());
		assertFalse(labels(items).contains("if"));
		assertFalse(labels(items).contains("void"));
	}

	@Test
	public void templatesAreSnippetsWithTheirCodeAsDocumentation() throws Exception {
		List<CompletionItem> items = completeAfterTyping("    |\n");
		// The keyword and the templates of the same word are all proposed: the client tells them by their kind and their detail
		List<CompletionItem> ifs = items.stream().filter(i -> i.getLabel().equals("if")).collect(Collectors.toList());
		assertEquals(3, ifs.size());
		CompletionItem ifThen = ifs.stream().filter(i -> i.getKind() == CompletionItemKind.Snippet && i.getInsertTextFormat() == InsertTextFormat.Snippet
				&& !i.getTextEdit().getNewText().contains("else")).findFirst().get();
		assertEquals("if (${1:condition}) {\n\t$0\n}", ifThen.getTextEdit().getNewText());
		assertEquals("If-then conditional", ifThen.getDetail());
		// A loop over a collection that is visible: only its variable is left to choose
		CompletionItem loop = items.stream().filter(i -> i.getTextEdit() != null && i.getTextEdit().getNewText().startsWith("for (${1:")
				&& i.getTextEdit().getNewText().contains(" : ")).findFirst().get();
		assertEquals(CompletionItemKind.Snippet, loop.getKind());
		// Its documentation is its code, shown as such
		CompletionItem resolved = remote.getTextDocumentService().resolveCompletionItem(ifThen).get(60, TimeUnit.SECONDS);
		assertEquals("```fml\nif (condition) {\n\t\n}\n```", resolved.getDocumentation().getRight().getValue());
		// The declarations are templates too, where a member begins
		type("    return 1;\n");
		int line = A_HEAD.split("\n", -1).length - 3;
		List<CompletionItem> members = complete(aUri, line, 2);
		assertTrue(labels(members).toString(), labels(members).contains("action_scheme()"));
	}

	private static org.eclipse.lsp4j.SignatureHelp signatureHelpAfterTyping(String statementsWithCaret) throws Exception {
		type(statementsWithCaret.replace("|", ""));
		String upToCaret = statementsWithCaret.substring(0, statementsWithCaret.indexOf('|'));
		int line = A_HEAD.split("\n", -1).length - 1 + (int) upToCaret.chars().filter(c -> c == '\n').count();
		int character = upToCaret.length() - (upToCaret.lastIndexOf('\n') + 1);
		return remote.getTextDocumentService().signatureHelp(new org.eclipse.lsp4j.SignatureHelpParams(new TextDocumentIdentifier(aUri),
				new Position(line, character))).get(60, TimeUnit.SECONDS);
	}

	@Test
	public void theArgumentsOfACall() throws Exception {
		org.eclipse.lsp4j.SignatureHelp help = signatureHelpAfterTyping("    return item.describe(\"x\", |\n");
		assertNotNull(help);
		assertEquals(1, help.getActiveParameter().intValue());
		assertEquals("describe(String prefix, int times) : String", help.getSignatures().get(help.getActiveSignature()).getLabel());
		assertEquals(List.of("String prefix", "int times"), help.getSignatures().get(0).getParameters().stream()
				.map(p -> p.getLabel().getLeft()).collect(Collectors.toList()));
		// The first argument
		assertEquals(0, signatureHelpAfterTyping("    return item.describe(|\n").getActiveParameter().intValue());
		// Not in a call, or a receiver that does not resolve
		assertNull(signatureHelpAfterTyping("    if (|\n"));
		assertNull(signatureHelpAfterTyping("    nothing.describe(|\n"));
		// The names that fit the parameter come first: total is an int, item is not
		List<CompletionItem> items = completeAfterTyping("    return item.describe(\"x\", |\n");
		assertTrue(find(items, "total").getSortText().compareTo(find(items, "item").getSortText()) < 0);
	}

	@Test
	public void annotationsAfterAnAtSign() throws Exception {
		String typed = A_TEXT.replace("  int total;\n", "  @|\n  int total;\n");
		int caret = typed.indexOf('|');
		String text = typed.replace("|", "");
		remote.getTextDocumentService().didChange(new DidChangeTextDocumentParams(new VersionedTextDocumentIdentifier(aUri, ++version),
				List.of(new TextDocumentContentChangeEvent(text))));
		String upTo = text.substring(0, caret);
		List<CompletionItem> items = complete(aUri, (int) upTo.chars().filter(c -> c == '\n').count(), caret - (upTo.lastIndexOf('\n') + 1));
		// Before a property
		assertEquals(List.of("Description"), labels(items));
		assertEquals("Description(\"${1:description}\")", items.get(0).getTextEdit().getNewText());
		assertEquals(CompletionItemKind.Interface, items.get(0).getKind());
	}

	@Test
	public void theCandidateOfASelect() throws Exception {
		// Item is a concept of an imported unit
		List<CompletionItem> items = completeAfterTyping("    total = select Item from (this) where (selected.|\n");
		assertTrue(labels(items).toString(), labels(items).containsAll(List.of("count", "label", "twice")));
		assertEquals(List.of("from", "with"), labels(completeAfterTyping("    total = select Item |\n")));
	}

	@Test
	public void aJavaClassComesWithItsImport() throws Exception {
		CompletionItem list = completeAfterTyping("    total = new ArrayLi|\n").stream().filter(i -> i.getDetail().equals("java.util.ArrayList"))
				.findFirst().get();
		assertEquals("ArrayList", list.getTextEdit().getNewText());
		assertEquals(1, list.getAdditionalTextEdits().size());
		assertEquals("\nimport java.util.ArrayList;", list.getAdditionalTextEdits().get(0).getNewText());
		// After the import of B, the third line
		assertEquals(2, list.getAdditionalTextEdits().get(0).getRange().getStart().getLine());
	}

	/** What the text does not import is not taken for imported (CORE-F-39) */
	@Test
	public void aClassWrittenWithItsQualifiedNameIsNotImported() throws Exception {
		remote.getTextDocumentService().documentSymbol(new DocumentSymbolParams(new TextDocumentIdentifier(qUri))).get(60, TimeUnit.SECONDS);
		FMLCompilationUnit unit = workspace.findResource(qUri).getLoadedResourceData();
		assertEquals(List.of(), unit.getJavaImports());
		assertEquals(List.of(), unit.getUseDeclarations());

		String typed = Q_TEXT.replace("kept = null;", "kept = new ArrayLi");
		change(qUri, 2, typed);
		assertComesWithItsImport(qUri, typed, "ArrayLi", "java.util.ArrayList");
	}

	/** Completes at the end of {@code kept = new <prefix>}, the only statement of fill() */
	private static void assertComesWithItsImport(String uri, String text, String prefix, String qualified) throws Exception {
		int offset = text.indexOf("kept = new " + prefix) + ("kept = new " + prefix).length();
		int line = (int) text.substring(0, offset).chars().filter(c -> c == '\n').count();
		List<CompletionItem> items = complete(uri, line, offset - (text.lastIndexOf('\n', offset - 1) + 1)).stream()
				.filter(i -> qualified.equals(i.getDetail())).collect(Collectors.toList());
		assertEquals(items.toString(), 1, items.size());
		assertNotNull("no import added", items.get(0).getAdditionalTextEdits());
		assertEquals("import " + qualified + ";", items.get(0).getAdditionalTextEdits().get(0).getNewText().trim());
	}

	/** The model declares the import again when a property is added: the text is what counts (CORE-F-39) */
	@Test
	public void norIsTheClassOfAPropertyAddedSinceTheUnitWasOpened() throws Exception {
		String opened = Q_TEXT.replace("Q", "Added");
		remote.getTextDocumentService().didOpen(new DidOpenTextDocumentParams(new TextDocumentItem(addedUri, "fml", 1, opened)));
		String added = opened.replace("  concept Part", "  java.util.LinkedList<String> other;\n  concept Part");
		change(addedUri, 2, added);
		remote.getTextDocumentService().documentSymbol(new DocumentSymbolParams(new TextDocumentIdentifier(addedUri))).get(60, TimeUnit.SECONDS);
		String typed = added.replace("kept = null;", "kept = new LinkedLi");
		change(addedUri, 3, typed);
		assertComesWithItsImport(addedUri, typed, "LinkedLi", "java.util.LinkedList");
	}

	/** The unit loaded from the disk has declarations its text does not have */
	@Test
	public void norInADocumentOpenedOnATextThatDoesNotParse() throws Exception {
		String typed = Q_TEXT.replace("Q", "Broken").replace("kept = null;", "kept = new ArrayLi");
		remote.getTextDocumentService().didOpen(new DidOpenTextDocumentParams(new TextDocumentItem(brokenUri, "fml", 1, typed)));
		assertComesWithItsImport(brokenUri, typed, "ArrayLi", "java.util.ArrayList");
	}

	private static void change(String uri, int newVersion, String text) {
		remote.getTextDocumentService().didChange(new DidChangeTextDocumentParams(new VersionedTextDocumentIdentifier(uri, newVersion),
				List.of(new TextDocumentContentChangeEvent(text))));
	}

	@Test
	public void nothingFollowsADotThatDoesNotResolve() throws Exception {
		assertTrue(completeAfterTyping("    return nothingLikeThis.|\n").isEmpty());
	}

	@Test
	public void aDocumentOfTheWorkspaceThatWasNeverParsedIsCompletedFromItsText() throws Exception {
		// Not a unit of the workspace: the engine reads the text alone
		String uri = "untitled:Other.fml";
		remote.getTextDocumentService().didOpen(new DidOpenTextDocumentParams(new TextDocumentItem(uri, "fml", 1, "use org.foo.Bar \n")));
		List<CompletionItem> items = complete(uri, 0, "use org.foo.Bar ".length());
		assertEquals(List.of("as"), labels(items));
	}

	@Test
	public void resolveReadsTheDescriptionFromTheModel() throws Exception {
		List<CompletionItem> items = completeAfterTyping("    return item.|\n");
		CompletionItem count = find(items, "count");
		// Not computed with the answer: the client asks for it when it shows the item
		assertNull(count.getDocumentation());
		assertNotNull(count.getData());
		CompletionItem resolved = remote.getTextDocumentService().resolveCompletionItem(count).get(60, TimeUnit.SECONDS);
		assertEquals("How many items", resolved.getDocumentation().getRight().getValue());
		// An item of a former answer is no longer resolvable: it comes back as it was
		completeAfterTyping("    return item.|\n");
		CompletionItem stale = remote.getTextDocumentService().resolveCompletionItem(count).get(60, TimeUnit.SECONDS);
		assertEquals("count", stale.getLabel());
	}

	@Test
	public void resolveKeepsAnItemWithoutDocumentation() throws Exception {
		CompletionItem keyword = completeAfterTyping("    |\n").stream()
				.filter(i -> i.getLabel().equals("if") && i.getKind() == CompletionItemKind.Keyword).findFirst().get();
		CompletionItem resolved = remote.getTextDocumentService().resolveCompletionItem(keyword).get(60, TimeUnit.SECONDS);
		assertEquals("if", resolved.getLabel());
		assertNull(resolved.getDocumentation());
	}

	/** A client that ignores what the server sends it */
	private static class RecordingClient implements LanguageClient {
		@Override
		public void telemetryEvent(Object object) {
		}

		@Override
		public void publishDiagnostics(PublishDiagnosticsParams diagnostics) {
			published.add(diagnostics);
		}

		@Override
		public void showMessage(MessageParams messageParams) {
		}

		@Override
		public CompletableFuture<MessageActionItem> showMessageRequest(ShowMessageRequestParams requestParams) {
			return CompletableFuture.completedFuture(null);
		}

		@Override
		public void logMessage(MessageParams message) {
		}
	}
}
