package org.openflexo.foundation.fml.completion.contributors;

import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

import org.openflexo.connie.Bindable;
import org.openflexo.connie.BindingModel;
import org.openflexo.connie.BindingVariable;
import org.openflexo.connie.type.TypeUtils;
import org.openflexo.foundation.fml.FMLCompilationUnit;
import org.openflexo.foundation.fml.FMLTechnologyAdapter;
import org.openflexo.foundation.fml.completion.CompletionContext;
import org.openflexo.foundation.fml.completion.CompletionContributor;
import org.openflexo.foundation.fml.completion.CompletionSink;
import org.openflexo.foundation.fml.completion.FMLCompletion;
import org.openflexo.foundation.fml.completion.Insertion;
import org.openflexo.foundation.fml.completion.Kind;
import org.openflexo.foundation.fml.completion.Segment;
import org.openflexo.foundation.fml.completion.Site;
import org.openflexo.localization.LocalizedDelegate;

/**
 * The templates of FML: a skeleton of a concept, of an event, of an enumeration or of a behaviour where a member begins, a control structure
 * where a statement begins. A template is proposed under the word that triggers it ({@code concept}, {@code if}, {@code for}), next to the
 * keyword of the same name; its places to fill in are tabulated.
 *
 * <p>
 * The {@code for} over a collection is proposed once for each collection that is visible: {@code for (Item item : items)}, the type and the
 * collection being known, only the name of the variable is left to choose.
 * </p>
 *
 * <p>
 * Their short descriptions are those of the dictionary of the FML technology adapter, in the language of the platform; a request with no
 * unit, or no technology adapter, has none of them.
 * </p>
 */
public class TemplateContributor implements CompletionContributor {

	/** All the templates have it: one block, after the names and the types, before the keywords */
	static final double RELEVANCE = 8;
	/** The loop over a collection that is visible is more to the point than the generic one */
	private static final double SPECIFIC = 1;

	@Override
	public Set<Site> sites() {
		return Set.of(Site.DECLARATION_BODY, Site.STATEMENT, Site.PROPERTY_BLOCK);
	}

	@Override
	public void contribute(CompletionContext context, CompletionSink sink) {
		LocalizedDelegate locales = localesOf(context.unit());
		if (locales == null) {
			return;
		}
		// A template is a whole declaration or statement: it begins where one begins
		List<String> tokens = context.statementTokens();
		if (context.site() == Site.PROPERTY_BLOCK) {
			accessors(context, sink, locales);
		}
		else if (context.site() == Site.DECLARATION_BODY) {
			if (!tokens.contains("abstract")) {
				declarations(context, sink, locales);
			}
		}
		else if (tokens.isEmpty()) {
			statements(context, sink, locales);
		}
	}

	static LocalizedDelegate localesOf(FMLCompilationUnit unit) {
		if (unit == null || unit.getServiceManager() == null || unit.getServiceManager().getTechnologyAdapterService() == null) {
			return null;
		}
		FMLTechnologyAdapter fml = unit.getServiceManager().getTechnologyAdapterService().getTechnologyAdapter(FMLTechnologyAdapter.class);
		return fml != null ? fml.getLocales() : null;
	}

	private void declarations(CompletionContext context, CompletionSink sink, LocalizedDelegate locales) {
		add(context, sink, locales, "concept", "new_concept_template", text("concept "), place(1, "NewConcept"), text(" {\n\t"), Segment.CURSOR,
				text("\n}"));
		add(context, sink, locales, "event", "new_event_template", text("event "), place(1, "NewEvent"), text(" {\n\t"), Segment.CURSOR,
				text("\n}"));
		add(context, sink, locales, "enum", "new_enum_template", text("enum "), place(1, "NewEnum"),
				text(" {\n\tVALUE_1,\n\tVALUE_2,\n\tVALUE_3"), Segment.CURSOR, text("\n}"));
		// A property defined by its behaviours (spec 6.7): the declaration ends with ";" after the closing brace
		add(context, sink, locales, "get property", "get_property_template", place(1, "String"), text(" "), place(2, "propertyName"),
				text(" {\n\t"), place(1, "String"), text(" get() {\n\t\t"), Segment.CURSOR, text("\n\t}\n};"));
		add(context, sink, locales, "get/set property", "get_set_property_template", place(1, "String"), text(" "),
				place(2, "propertyName"), text(" {\n\t"), place(1, "String"), text(" get() {\n\t\t"), Segment.CURSOR,
				text("\n\t}\n\tset("), place(1, "String"), text(" value) {\n\t\t\n\t}\n};"));
		add(context, sink, locales, "exception", "new_exception_template", text("exception "), place(1, "NewException"), text(" {\n\t"),
				Segment.CURSOR, text("\n}"));
		add(context, sink, locales, "abstract concept", "new_abstract_concept_template", text("abstract concept "),
				place(1, "NewConcept"), text(" {\n\t"), Segment.CURSOR, text("\n}"));
		add(context, sink, locales, "list property", "list_property_template", place(1, "Type"), text("[0,*] "), place(2, "items"),
				text(";"), Segment.CURSOR);
		add(context, sink, locales, "expression property", "expression_property_template", place(1, "String"), text(" "),
				place(2, "propertyName"), text(" values "), place(3, "expression"), text(";"), Segment.CURSOR);
		// Neither a listener nor an invariant has a visibility (spec 7.7, 5.7)
		if (context.statementTokens().isEmpty()) {
			add(context, sink, locales, "listen", "listen_template", text("listen "), place(1, "Event"), text(" from "), place(2, "this"),
					text(" {\n\t"), Segment.CURSOR, text("\n}"));
			add(context, sink, locales, "assert", "assert_template", text("assert "), place(1, "condition"), text(";"), Segment.CURSOR);
		}
		add(context, sink, locales, "action_scheme()", "new_action_scheme_template", place(1, "Type"), text(" "), place(2, "behaviour_name"),
				text("() {\n\t"), Segment.CURSOR, text("\n}"));
		add(context, sink, locales, "create()", "new_anonymous_creation_scheme_template", text("create() {\n\t"), Segment.CURSOR, text("\n}"));
		add(context, sink, locales, "create::creation_scheme()", "new_creation_scheme_template", text("create::"),
				place(1, "behaviour_name"), text("() {\n\t"), Segment.CURSOR, text("\n}"));
		add(context, sink, locales, "delete()", "new_anonymous_deletion_scheme_template", text("delete() {\n\t"), Segment.CURSOR, text("\n}"));
		add(context, sink, locales, "delete::deletion_scheme()", "new_deletion_scheme_template", text("delete::"),
				place(1, "behaviour_name"), text("() {\n\t"), Segment.CURSOR, text("\n}"));
	}

	/** The two behaviours of a property defined by {@code get} and {@code set} (spec 6.7) */
	private void accessors(CompletionContext context, CompletionSink sink, LocalizedDelegate locales) {
		String type = context.propertyBlockType();
		add(context, sink, locales, "get", "get_template", place(1, type), text(" get() {\n\t"), Segment.CURSOR, text("\n}"));
		add(context, sink, locales, "set", "set_template", text("set("), place(1, type), text(" value) {\n\t"), Segment.CURSOR, text("\n}"));
	}

	private void statements(CompletionContext context, CompletionSink sink, LocalizedDelegate locales) {
		add(context, sink, locales, "try", "try_template", text("try {\n\t"), Segment.CURSOR, text("\n}\ncatch ("),
				place(1, "FMLError"), text(" "), place(2, "e"), text(") {\n\t\n}"));
		add(context, sink, locales, "select", "select_template", text("List<"), place(1, "Type"), text("> "), place(2, "items"),
				text(" = select "), place(1, "Type"), text(" from "), place(3, "this"), text(";"), Segment.CURSOR);
		add(context, sink, locales, "select unique", "select_unique_template", place(1, "Type"), text(" "), place(2, "item"),
				text(" = select unique "), place(1, "Type"), text(" from "), place(3, "this"), text(" where (selected."),
				place(4, "property"), text(" == "), place(5, "value"), text(");"), Segment.CURSOR);
		add(context, sink, locales, "begin match", "match_template", text("MatchingSet<"), place(1, "Type"),
				text("> matches = begin match "), place(1, "Type"), text(" from this;\nfor ("), place(2, "Source"), text(" "),
				place(3, "source"), text(" : "), place(4, "sources"), text(") {\n\tmatch "), place(1, "Type"),
				text(" in matches from this where ("), place(5, "property"), text(" = "), place(3, "source"), text(") unmatched: new "),
				place(1, "Type"), text("("), place(3, "source"), text(");"), Segment.CURSOR, text("\n}\nend match "), place(1, "Type"),
				text(" in matches unmatched: delete();"));
		add(context, sink, locales, "fire", "fire_template", text("fire new "), place(1, "Event"), text("("), Segment.CURSOR, text(");"));
		add(context, sink, locales, "throw", "throw_template", text("throw new "), place(1, "Failure"), text("("), Segment.CURSOR,
				text(");"));
		add(context, sink, locales, "log", "log_template", text("log \""), Segment.CURSOR, text("\";"));
		for (Supplier<List<Segment>> loop : loopsOverVisibleCollections(context)) {
			add(context, sink, locales, "for", "forloop_template", SPECIFIC, loop.get());
		}
		add(context, sink, locales, "for", "forloop_template", text("for ("), place(1, "Type"), text(" "), place(2, "item"), text(" : "),
				place(3, "collection"), text(") {\n\t"), Segment.CURSOR, text("\n}"));
		add(context, sink, locales, "for", "foriteratorloop_template", text("for (int "), place(1, "i"), text(" = 0; "), place(1, "i"),
				text(" < "), place(2, "10"), text("; "), place(1, "i"), text("++) {\n\t"), Segment.CURSOR, text("\n}"));
		add(context, sink, locales, "if", "ifcond_template", text("if ("), place(1, "condition"), text(") {\n\t"), Segment.CURSOR, text("\n}"));
		add(context, sink, locales, "if", "ifelse_template", text("if ("), place(1, "condition"), text(") {\n\t"), Segment.CURSOR,
				text("\n}\nelse {\n\t\n}"));
		add(context, sink, locales, "do", "do_template", text("do {\n\t"), Segment.CURSOR, text("\n} while ("), place(1, "condition"),
				text(");"));
		add(context, sink, locales, "while", "while_template", text("while ("), place(1, "condition"), text(") {\n\t"), Segment.CURSOR,
				text("\n}"));
	}

	/**
	 * One {@code for} for each visible variable that is a collection of something: {@code for (Item item : items)}. A variable hidden by a
	 * nearer one is not proposed; the name of the new variable is not one that is already visible.
	 */
	private List<Supplier<List<Segment>>> loopsOverVisibleCollections(CompletionContext context) {
		List<Supplier<List<Segment>>> loops = new ArrayList<>();
		Bindable bindable = context.disconnectedBindable();
		BindingModel model = bindable != null ? bindable.getBindingModel() : null;
		if (model == null || model.getAccessibleBindingVariables() == null) {
			return loops;
		}
		Set<String> visible = new HashSet<>();
		for (BindingVariable variable : model.getAccessibleBindingVariables()) {
			visible.add(variable.getVariableName());
		}
		Set<String> seen = new HashSet<>();
		for (BindingVariable variable : model.getAccessibleBindingVariables()) {
			Type element = elementTypeOf(variable.getType());
			if (element == null || !seen.add(variable.getVariableName())) {
				continue;
			}
			String type = TypeUtils.simpleRepresentation(element);
			String name = freeName(decapitalize(type), visible);
			String collection = variable.getVariableName();
			loops.add(() -> segments(text("for ("), place(1, type), text(" "), place(2, name), text(" : " + collection + ") {\n\t"),
					Segment.CURSOR, text("\n}")));
		}
		return loops;
	}

	/** @return the type of the elements of a collection ({@code List<Item>}), or null when the type is not a collection of one type */
	private static Type elementTypeOf(Type type) {
		if (!(type instanceof ParameterizedType parameterized) || parameterized.getActualTypeArguments().length != 1) {
			return null;
		}
		Class<?> base = TypeUtils.getBaseClass(type);
		Type element = parameterized.getActualTypeArguments()[0];
		return base != null && Iterable.class.isAssignableFrom(base) && !(element instanceof java.lang.reflect.WildcardType) ? element : null;
	}

	private static String decapitalize(String name) {
		return name.isEmpty() ? "item" : Character.toLowerCase(name.charAt(0)) + name.substring(1);
	}

	private static String freeName(String wanted, Set<String> visible) {
		return visible.contains(wanted) || isKeyword(wanted) ? wanted + "Item" : wanted;
	}

	private static boolean isKeyword(String word) {
		return org.openflexo.foundation.fml.FMLKeywords.isKeyword(word);
	}

	private static Segment text(String text) {
		return new Segment.Text(text);
	}

	private static Segment place(int index, String defaultText) {
		return new Segment.Placeholder(index, defaultText);
	}

	private static List<Segment> segments(Segment... segments) {
		return List.of(segments);
	}

	private void add(CompletionContext context, CompletionSink sink, LocalizedDelegate locales, String label, String key, Segment... segments) {
		add(context, sink, locales, label, key, 0, List.of(segments));
	}

	private void add(CompletionContext context, CompletionSink sink, LocalizedDelegate locales, String label, String key, double bonus,
			List<Segment> segments) {
		Insertion insertion = new Insertion(context.replaceRange(), segments);
		String code = insertion.plainText();
		sink.add(FMLCompletion.of(label, Kind.SNIPPET, insertion).withDetail(locales.localizedForKey(key + ".shortDesc"))
				.withDocumentation(() -> code).withRelevance(RELEVANCE + bonus));
	}
}
