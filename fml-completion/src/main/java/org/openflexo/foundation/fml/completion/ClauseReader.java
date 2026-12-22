package org.openflexo.foundation.fml.completion;

import java.util.Deque;
import java.util.List;

import org.openflexo.foundation.fml.completion.LexicalContext.Clause;

/**
 * Reads, from the tokens of the current statement, the {@code select}, {@code match} or {@code begin match} the caret is in (spec 10.2 and
 * 10.9), and where in it: the type, the source, the conditions of the {@code where}. Nothing is parsed: the statement being typed rarely
 * does.
 */
final class ClauseReader {

	private ClauseReader() {
	}

	/**
	 * @param statement
	 *            the tokens of the statement before the word being typed
	 * @param openParens
	 *            the open parentheses, innermost first: the index of the token that opens each
	 */
	static Clause read(List<String> statement, Deque<int[]> openParens) {
		int action = -1;
		for (int i = statement.size() - 1; i >= 0; i--) {
			String t = statement.get(i);
			if ("select".equals(t) || "match".equals(t) && (i == 0 || !"end".equals(statement.get(i - 1)))) {
				action = i;
				break;
			}
		}
		if (action < 0) {
			return null;
		}
		String kind = statement.get(action);
		if ("match".equals(kind) && action > 0 && "begin".equals(statement.get(action - 1))) {
			kind = "begin match";
		}

		// The where clause that is still open, whatever is nested in it
		int whereParen = -1;
		for (int[] open : openParens) {
			if (open[0] > action && "where".equals(statement.get(open[0] - 1))) {
				whereParen = open[0];
			}
		}

		int i = action + 1;
		if (i < statement.size() && "unique".equals(statement.get(i))) {
			i++;
		}
		StringBuilder type = new StringBuilder();
		while (i < statement.size() && isName(statement.get(i)) && !isClauseKeyword(statement.get(i))) {
			type.append(statement.get(i++));
			if (i < statement.size() && ".".equals(statement.get(i))) {
				type.append(statement.get(i++));
			}
			else {
				break;
			}
		}
		if (type.length() == 0) {
			return null;
		}

		if (whereParen >= 0) {
			boolean atStartOfArgument = openParens.peek()[0] == whereParen
					&& ("(".equals(last(statement)) || ",".equals(last(statement)));
			return new Clause(kind, type.toString(), Clause.Stage.IN_WHERE, atStartOfArgument);
		}

		// Out of the where: what was written after the type, outside the parentheses
		int depth = 0;
		boolean in = false;
		boolean from = false;
		boolean where = false;
		for (int j = i; j < statement.size(); j++) {
			String t = statement.get(j);
			if ("(".equals(t)) {
				depth++;
			}
			else if (")".equals(t)) {
				depth--;
			}
			else if (depth == 0) {
				in |= "in".equals(t);
				from |= "from".equals(t);
				where |= "where".equals(t);
			}
		}
		if (depth > 0) {
			return null;
		}
		String previous = last(statement);
		boolean expressionWritten = previous != null && (")".equals(previous) || isName(previous) && !isClauseKeyword(previous));
		if (where) {
			return ")".equals(previous) ? new Clause(kind, type.toString(), Clause.Stage.AFTER_WHERE, false) : null;
		}
		if (from) {
			return expressionWritten ? new Clause(kind, type.toString(), Clause.Stage.AFTER_FROM, false) : null;
		}
		if (in) {
			return expressionWritten ? new Clause(kind, type.toString(), Clause.Stage.AFTER_IN, false) : null;
		}
		// The type is written: nothing but a clause keyword comes next
		return i == statement.size() ? new Clause(kind, type.toString(), Clause.Stage.AFTER_TYPE, false) : null;
	}

	private static boolean isClauseKeyword(String token) {
		return "from".equals(token) || "where".equals(token) || "in".equals(token) || "with".equals(token) || "unmatched".equals(token);
	}

	private static boolean isName(String token) {
		return !token.isEmpty() && Character.isJavaIdentifierStart(token.charAt(0));
	}

	private static String last(List<String> statement) {
		return statement.isEmpty() ? null : statement.get(statement.size() - 1);
	}
}
