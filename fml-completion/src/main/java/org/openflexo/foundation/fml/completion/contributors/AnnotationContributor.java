package org.openflexo.foundation.fml.completion.contributors;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.openflexo.foundation.fml.FlexoBehaviourArgument;
import org.openflexo.foundation.fml.completion.CompletionContext;
import org.openflexo.foundation.fml.completion.CompletionContributor;
import org.openflexo.foundation.fml.completion.CompletionSink;
import org.openflexo.foundation.fml.completion.FMLCompletion;
import org.openflexo.foundation.fml.completion.Insertion;
import org.openflexo.foundation.fml.completion.Kind;
import org.openflexo.foundation.fml.completion.Segment;
import org.openflexo.foundation.fml.completion.Site;

/**
 * The annotations (spec chapter 11). After an {@code @}: those that mean something for the declaration that follows the caret (the model, a
 * concept, a property, a behaviour), and, in the arguments of {@code @UI}, the widgets of the arguments of a behaviour. A name the platform
 * does not know is kept like any other and does nothing, so only the known ones are proposed.
 */
public class AnnotationContributor implements CompletionContributor {

	private static final double RELEVANCE = 20;

	/** What the annotation precedes, as far as the text after the caret says */
	enum Target {
		MODEL, CONCEPT, PROPERTY, BEHAVIOUR, ANY_MEMBER
	}

	private record Annotation(String name, String form, Set<Target> targets, List<Segment> arguments) {
	}

	private static final List<Annotation> ANNOTATIONS = List.of(
			annotation("URI", "@URI(\"…\")", Set.of(Target.MODEL), quoted("uri")),
			annotation("Version", "@Version(\"…\")", Set.of(Target.MODEL), quoted("0.1")),
			annotation("Description", "@Description(\"…\")", Set.of(Target.MODEL, Target.CONCEPT, Target.PROPERTY, Target.BEHAVIOUR),
					quoted("description")),
			annotation("Author", "@Author(\"…\")", Set.of(Target.MODEL, Target.CONCEPT), quoted("name")),
			annotation("Renderer", "@Renderer(expression)", Set.of(Target.MODEL, Target.CONCEPT), single("name")),
			annotation("Inspector", "@Inspector(\"File.inspector\")", Set.of(Target.MODEL, Target.CONCEPT), quoted("File.inspector")),
			annotation("UI", "@UI(…)", Set.of(Target.MODEL, Target.CONCEPT, Target.BEHAVIOUR), List.of(new Segment.Cursor())),
			annotation("Visible", "@Visible(expression)", Set.of(Target.BEHAVIOUR), single("true")),
			annotation("Enable", "@Enable(expression)", Set.of(Target.BEHAVIOUR), single("true")));

	private static Annotation annotation(String name, String form, Set<Target> targets, List<Segment> arguments) {
		return new Annotation(name, form, targets, arguments);
	}

	private static List<Segment> quoted(String text) {
		return List.of(new Segment.Text("\""), new Segment.Placeholder(1, text), new Segment.Text("\""));
	}

	private static List<Segment> single(String expression) {
		return List.of(new Segment.Placeholder(1, expression));
	}

	@Override
	public Set<Site> sites() {
		return Set.of(Site.ANNOTATION_NAME);
	}

	@Override
	public void contribute(CompletionContext context, CompletionSink sink) {
		String text = context.request().text();
		int after = context.replaceRange().end();
		// The arguments may be there already: only the name is written then
		boolean hasArguments = nextNonBlank(text, after) == '(';
		if (context.enclosingAnnotation() != null) {
			if ("UI".equals(context.enclosingAnnotation())) {
				for (FlexoBehaviourArgument.WidgetType widget : FlexoBehaviourArgument.WidgetType.values()) {
					add(context, sink, widget.getAnnotation(), "@" + widget.getAnnotation() + "(value = \"argument\", label = \"key\")",
							List.of(new Segment.Text("value = \""), new Segment.Placeholder(1, "argument"), new Segment.Text("\", label = \""),
									new Segment.Placeholder(2, "key"), new Segment.Text("\"")),
							hasArguments);
				}
			}
			return;
		}
		Target target = context.isAtTopLevel() ? Target.MODEL : targetAfter(text, after);
		for (Annotation annotation : ANNOTATIONS) {
			if (target == Target.ANY_MEMBER
					? annotation.targets().stream().anyMatch(t -> t != Target.MODEL)
					: annotation.targets().contains(target)) {
				add(context, sink, annotation.name(), annotation.form(), annotation.arguments(), hasArguments);
			}
		}
	}

	private static void add(CompletionContext context, CompletionSink sink, String name, String form, List<Segment> arguments,
			boolean hasArguments) {
		List<Segment> template = new ArrayList<>();
		template.add(new Segment.Text(name));
		if (!hasArguments) {
			template.add(new Segment.Text("("));
			template.addAll(arguments);
			template.add(new Segment.Text(")"));
		}
		sink.add(FMLCompletion.of(name, Kind.ANNOTATION, new Insertion(context.replaceRange(), template)).withDetail(form)
				.withRelevance(RELEVANCE));
	}

	private static char nextNonBlank(String text, int from) {
		int i = from;
		while (i < text.length() && Character.isWhitespace(text.charAt(i))) {
			i++;
		}
		return i < text.length() ? text.charAt(i) : 0;
	}

	/**
	 * @return the kind of the declaration that follows the caret: the annotations and comments in between are skipped, and the words of the
	 *         header are read up to what ends it ({@code (} of a behaviour, {@code ;} or {@code =} of a property, the brace of a concept).
	 *         {@link Target#ANY_MEMBER} when nothing says it (the declaration is not written yet)
	 */
	static Target targetAfter(String text, int from) {
		int i = from;
		// The arguments of the annotation being written
		if (nextNonBlank(text, i) == '(') {
			i = endOfParentheses(text, text.indexOf('(', i));
		}
		StringBuilder header = new StringBuilder();
		while (i < text.length()) {
			char c = text.charAt(i);
			if (c == '/' && i + 1 < text.length() && text.charAt(i + 1) == '/') {
				int end = text.indexOf('\n', i);
				i = end < 0 ? text.length() : end;
			}
			else if (c == '/' && i + 1 < text.length() && text.charAt(i + 1) == '*') {
				int end = text.indexOf("*/", i + 2);
				i = end < 0 ? text.length() : end + 2;
			}
			else if (c == '@') {
				i++;
				while (i < text.length() && (Character.isJavaIdentifierPart(text.charAt(i)) || text.charAt(i) == '.')) {
					i++;
				}
				if (nextNonBlank(text, i) == '(') {
					i = endOfParentheses(text, text.indexOf('(', i));
				}
			}
			else if (c == '(' || c == ';' || c == '=' || c == '{' || c == '}') {
				return kindOfHeader(header.toString().trim(), c);
			}
			else {
				header.append(c);
				i++;
			}
		}
		return Target.ANY_MEMBER;
	}

	private static Target kindOfHeader(String header, char end) {
		for (String word : header.split("\\s+")) {
			switch (word) {
				case "concept":
				case "event":
				case "enum":
				case "exception":
					return Target.CONCEPT;
				case "model":
					return Target.MODEL;
				case "listen":
					return Target.BEHAVIOUR;
				case "with":
					// "Type name with Role(...)": a property bound to a role (a technology behaviour has its parenthesis before "with")
					return Target.PROPERTY;
				default:
					break;
			}
		}
		if (end == '(') {
			return header.isEmpty() ? Target.ANY_MEMBER : Target.BEHAVIOUR;
		}
		if ((end == ';' || end == '=' || end == '{') && header.indexOf(' ') > 0) {
			// "Type name;", "Type name = …", "Type name { get … }"
			return Target.PROPERTY;
		}
		return Target.ANY_MEMBER;
	}

	/** @return the index after the parenthesis that closes the one at {@code open}, strings skipped; the end of the text when it is not closed */
	private static int endOfParentheses(String text, int open) {
		int depth = 0;
		boolean inString = false;
		for (int i = open; i < text.length(); i++) {
			char c = text.charAt(i);
			if (inString) {
				if (c == '\\') {
					i++;
				}
				else if (c == '"') {
					inString = false;
				}
			}
			else if (c == '"') {
				inString = true;
			}
			else if (c == '(') {
				depth++;
			}
			else if (c == ')' && --depth == 0) {
				return i + 1;
			}
		}
		return text.length();
	}
}
