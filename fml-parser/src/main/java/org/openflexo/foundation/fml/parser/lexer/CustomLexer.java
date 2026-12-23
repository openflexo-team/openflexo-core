package org.openflexo.foundation.fml.parser.lexer;

import java.io.IOException;
import java.io.PushbackReader;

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

	public CustomLexer(PushbackReader in, EntryPointKind ep) {
		super(in);
		this.entryPoint = ep;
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
		if (returned instanceof TDot && (entryPoint == EntryPointKind.CompilationUnit || entryPoint == EntryPointKind.Binding)
				&& precedesAnExpression(previousToken)) {
			returned = new TCandidateDot(returned.getText(), returned.getLine(), returned.getPos());
		}
		previousToken = returned;
		// System.out.println("Return token " + returned + " of " + returned.getClass() + " state=" + getStateAsString(state));
		return returned;
	}

	/**
	 * Return true when an expression, and not the rest of one, follows the given token: a dot found there is not a member access. The list is
	 * closed on purpose: after any token which is not in it, the dot stays what it was
	 */
	private static boolean precedesAnExpression(Token token) {
		return token instanceof TLPar || token instanceof TComma || token instanceof TAmpAmp || token instanceof TBarBar
				|| token instanceof TEmark || token instanceof TEq || token instanceof TNeq || token instanceof TLt || token instanceof TGt
				|| token instanceof TLteq || token instanceof TGteq || token instanceof TPlus || token instanceof TMinus
				|| token instanceof TStar || token instanceof TSlash || token instanceof TPercent || token instanceof TQmark
				|| token instanceof TColon;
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
