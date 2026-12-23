package org.openflexo.foundation.fml.parser.lexer;

import java.io.IOException;
import java.io.PushbackReader;

import org.openflexo.foundation.fml.parser.node.TKwSelect;
import org.openflexo.foundation.fml.parser.node.TKwMatch;
import org.openflexo.foundation.fml.parser.node.TKwBegin;
import org.openflexo.foundation.fml.parser.node.TRPar;
import org.openflexo.foundation.fml.parser.node.TKwWhere;
import org.openflexo.foundation.fml.parser.node.TCaret;
import org.openflexo.foundation.fml.parser.node.TBar;
import org.openflexo.foundation.fml.parser.node.TAmp;
import org.openflexo.foundation.fml.parser.node.TAssign;
import org.openflexo.foundation.fml.parser.node.TAmpAmp;
import org.openflexo.foundation.fml.parser.node.TBarBar;
import org.openflexo.foundation.fml.parser.node.TCandidateDot;
import org.openflexo.foundation.fml.parser.node.TColon;
import org.openflexo.foundation.fml.parser.node.TComma;
import org.openflexo.foundation.fml.parser.node.TDocumentationComment;
import org.openflexo.foundation.fml.parser.node.TDot;
import org.openflexo.foundation.fml.parser.node.TEmark;
import org.openflexo.foundation.fml.parser.node.TEndOfLineComment;
import org.openflexo.foundation.fml.parser.node.TEq;
import org.openflexo.foundation.fml.parser.node.TGt;
import org.openflexo.foundation.fml.parser.node.TGteq;
import org.openflexo.foundation.fml.parser.node.TLPar;
import org.openflexo.foundation.fml.parser.node.TLt;
import org.openflexo.foundation.fml.parser.node.TLteq;
import org.openflexo.foundation.fml.parser.node.TMinus;
import org.openflexo.foundation.fml.parser.node.TNeq;
import org.openflexo.foundation.fml.parser.node.TPercent;
import org.openflexo.foundation.fml.parser.node.TPlus;
import org.openflexo.foundation.fml.parser.node.TQmark;
import org.openflexo.foundation.fml.parser.node.TSlash;
import org.openflexo.foundation.fml.parser.node.TStar;
import org.openflexo.foundation.fml.parser.node.TTraditionalComment;
import org.openflexo.foundation.fml.parser.node.TWhiteSpace;
import org.openflexo.foundation.fml.parser.node.Token;

public class CustomLexer extends Lexer {

	/**
	 * The size of the pushback buffer a reader given to this lexer needs. The lexer reads ahead as long as a longer token may match, and
	 * gives back what it read when none does: an escaped identifier <code>{"..."}</code> is one token (CORE-F-5), so a <code>{</code>
	 * is followed by a read ahead up to the end of a string literal of the same line. The buffer must hold that line
	 */
	public static final int PUSHBACK_BUFFER_SIZE = 1 << 16;

	/**
	 * The pushback buffer for an input of known length: the lexer never gives back more than it read
	 */
	public static int pushbackBufferSize(int inputLength) {
		return Math.max(1, Math.min(PUSHBACK_BUFFER_SIZE, inputLength + 1));
	}

	public enum EntryPointKind {
		CompilationUnit {
			@Override
			public Token getToken(Lexer l) {
				return l.new0("", 0, 0);
			}

			@Override
			public State getState(Lexer l) {
				return State.NORMAL;
			}
		},
		Binding {
			@Override
			public Token getToken(Lexer l) {
				return l.new1("", 0, 0);
			}

			@Override
			public State getState(Lexer l) {
				return State.BINDING;
			}
		},
		Command {
			@Override
			public Token getToken(Lexer l) {
				return l.new2("", 0, 0);
			}

			@Override
			public State getState(Lexer l) {
				return State.COMMAND;
			}
		},
		Script {
			@Override
			public Token getToken(Lexer l) {
				return l.new3("", 0, 0);
			}

			@Override
			public State getState(Lexer l) {
				return State.SCRIPT;
			}
		};

		public abstract Token getToken(Lexer l);

		public abstract State getState(Lexer l);
	}

	private boolean started = false;
	private EntryPointKind entryPoint;
	// The last token which is neither a space nor a comment
	private Token previousToken;
	// Number of parentheses open in the current 'where' clause
	private int whereDepth = 0;
	// Whether the 'where' to come is the one of a 'select' or of a 'begin match'
	private boolean whereOfConditions = false;
	private final boolean bindingOfACondition;

	public CustomLexer(PushbackReader in, EntryPointKind ep) {
		this(in, ep, false);
	}

	/**
	 * @param bindingOfACondition
	 *            true when the {@link EntryPointKind#Binding} read is the condition of a {@code where} clause: a leading dot is then accepted
	 */
	public CustomLexer(PushbackReader in, EntryPointKind ep, boolean bindingOfACondition) {
		super(in);
		this.entryPoint = ep;
		this.bindingOfACondition = bindingOfACondition;
	}

	@Override
	public Token getToken() throws IOException, LexerException {
		if (!started) {
			this.started = true;
			this.state = this.entryPoint.getState(this);
			return this.entryPoint.getToken(this);
		}
		Token returned = super.getToken();
		if (returned instanceof TWhiteSpace || returned instanceof TTraditionalComment || returned instanceof TDocumentationComment
				|| returned instanceof TEndOfLineComment) {
			return returned;
		}
		if (returned instanceof TDot && beginsAnExpression()) {
			returned = new TCandidateDot(returned.getText(), returned.getLine(), returned.getPos());
		}
		followWhereClauses(returned);
		previousToken = returned;
		// System.out.println("Return token " + returned + " of " + returned.getClass() + " state=" + getStateAsString(state));
		return returned;
	}

	/**
	 * Return true when the dot just read begins an expression, and is therefore not a member access: it then designates the candidate of a
	 * {@code where} clause (CORE-F-21). This is only so inside the {@code where} clause of a {@code select} or of a {@code begin match} of a
	 * compilation unit, or in the text of a condition read alone: elsewhere it could not be read back. The list of tokens is closed on
	 * purpose: after any other one, the dot stays what it was
	 */
	private boolean beginsAnExpression() {
		if (entryPoint == EntryPointKind.Binding) {
			// Nothing precedes: the text of the binding begins with the dot
			return bindingOfACondition && (previousToken == null || precedesAnExpression(previousToken));
		}
		return entryPoint == EntryPointKind.CompilationUnit && whereDepth > 0 && precedesAnExpression(previousToken);
	}

	private static boolean precedesAnExpression(Token token) {
		return token instanceof TLPar || token instanceof TComma || token instanceof TAssign || token instanceof TAmpAmp
				|| token instanceof TBarBar || token instanceof TAmp || token instanceof TBar || token instanceof TCaret
				|| token instanceof TEmark || token instanceof TEq || token instanceof TNeq || token instanceof TLt || token instanceof TGt
				|| token instanceof TLteq || token instanceof TGteq || token instanceof TPlus || token instanceof TMinus
				|| token instanceof TStar || token instanceof TSlash || token instanceof TPercent || token instanceof TQmark
				|| token instanceof TColon;
	}

	/** Count the parentheses opened since the one of the current {@code where} clause, 0 outside such a clause */
	private void followWhereClauses(Token token) {
		// The 'where' of a 'match' states 'property = value' criteria, not conditions on a candidate
		if (token instanceof TKwSelect) {
			whereOfConditions = true;
		}
		else if (token instanceof TKwMatch) {
			whereOfConditions = previousToken instanceof TKwBegin;
		}
		if (token instanceof TLPar) {
			if (whereDepth > 0 || (previousToken instanceof TKwWhere && whereOfConditions)) {
				whereDepth++;
			}
		}
		else if (token instanceof TRPar && whereDepth > 0) {
			whereDepth--;
		}
	}

	private String getStateAsString(State state) {
		switch (state.id()) {
			case 0:
				return "NORMAL";
			case 1:
				return "BINDING";
			case 2:
				return "COMMAND";
			case 3:
				return "SCRIPT";
		}
		return "?";
	}

}
