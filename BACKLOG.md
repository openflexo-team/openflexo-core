# openflexo-core — Backlog

Features and evolutions to develop in openflexo-core, near to long term. Known bugs go to `KNOWN_DEFECTS.md`
(identifiers `CORE-D-<n>`), not here.

Identifiers are stable and never reused: `CORE-F-<n>`. Reference them from commits and from other entries.

Status legend: `TODO` · `IN PROGRESS` · `BLOCKED` · `DONE` · `DEFERRED`.

---

## FML language

### CORE-F-1 — Arbitrary min/max bounds on FlexoRole cardinality  ·  `TODO`

**GitHub:** [openflexo-team/openflexo-core#116](https://github.com/openflexo-team/openflexo-core/issues/116)

**Problem.** The FML grammar (`fml-parser/src/main/sablecc/fml.sablecc`, production `cardinality`) accepts any
bounds after a property type: `[2,8]`, `[2,*]`, `[*,5]`, `[1,5]`. `PropertyCardinality` (flexo-foundation) only
has four values — `ZeroOne`, `One`, `ZeroMany`, `OneMany` — so other bounds are read as `ZeroMany` (`OneMany`
for `[1,n]`) and lost in the model.

**Current state.** The parser raises a `SemanticAnalysisWarning` ("Cardinality [2,8] is not supported, read as
[0,*]"), and the syntax-preserving pretty-print keeps the original text; the normalized pretty-print writes the
degraded form.

**Existing FML using such bounds.**
- `flexo-test-resources/.../FMLParsingExamples/TestProperties.fml` — `String[2,8] auMoins2AuPlus8;`
- `flexo-test-resources/.../FMLParsingExamples/TestBasicTypes.fml` and
  `TestFMLPrettyPrint2/TestBasicTypesWithComments.fml` — `ConceptA[2,*] otherConceptsA;`

**To decide.**
- Metamodel shape: explicit lower/upper bound properties on `FlexoRole` (PAMELA `@Getter`/`@Setter`), or a
  richer cardinality value type replacing the `PropertyCardinality` enum.
- Compatibility: keep `PropertyCardinality` and `isMultipleCardinality()` working for existing callers, derived
  from the bounds.
- Parsing and pretty-printing: `ObjectNode.getCardinality` / `serializeCardinality` / `cardinalityContents`;
  drop the warning once bounds are representable.
- Runtime semantics: whether and where bounds are enforced (validation rules on instances, edition actions
  adding or removing values). How `One` / `OneMany` are enforced today must be checked first.
- Roles and model slots of technology adapters that carry a cardinality.

**Acceptance criteria.**
- `[2,8]`, `[2,*]`, `[*,5]` parse without warning and keep their bounds in the model.
- The normalized pretty-print writes the bounds and a round trip preserves them (extend `TestFMLPrettyPrint11`).
- `ZeroOne` / `One` / `ZeroMany` / `OneMany` behave as before; pretty-print tests and AutomatedTests stay green.

### CORE-F-3 — Reference an enumeration value in FML expressions  ·  `TODO`

**GitHub:** [openflexo-team/openflexo-core#117](https://github.com/openflexo-team/openflexo-core/issues/117)

**Problem.** FML can declare an enumeration (`enum Genre { NOVEL, POETRY }`) and a property typed with it (`Genre genre;`), but an
FML expression cannot designate one of its values, so such a property can neither be assigned nor compared from FML.

**Current state (verified 2026-09 by execution, on a throwaway fixture).**
- `genre = Genre.POETRY;` and `Genre.enumValues` do not parse: the grammar only accepts lower-case path prefixes
  (`identifier_prefix = lidentifier dot` in `fml.sablecc`), so a type name cannot start a path. The parse error empties the whole
  compilation unit.
- `genre = POETRY;` parses (`composite_ident`, `{constant}` form) but does not resolve (`BindingVariable POETRY does not exist`); the
  property stays null.
- `enumValues` is only offered on an expression already typed with the enumeration (`FMLBindingFactory`, `EnumValuesPathElement`), e.g.
  `genre.enumValues`, which requires to already hold a value.
- No test executes an enumeration: `TestEnum.fml` (flexo-test-resources) is only parsed.

**Existing machinery.** `FlexoEnum` / `FlexoEnumValue` (each value is a `FlexoConcept`), run-time `FlexoEnumInstance`s shared by the
whole application (`FlexoEnum.getInstances()`), `FlexoEnumType`, `FlexoEnumValueActorReference` persisting a value in an instance.

**To decide.**
- Syntax: qualified access (`Genre.POETRY`, which requires accepting a type name as path prefix), bare constant resolved against the
  expected type (`genre = POETRY`), or both.
- Binding resolution: a path element or binding variable resolving to the shared `FlexoEnumInstance`; typing as `FlexoEnumType`.
- Comparison semantics (`genre == POETRY`) and use in `select … where`.

**Acceptance criteria.**
- A value can be assigned to and compared with an enumeration-typed property from an FML behaviour, and read back from a script.
- The value is persisted and reloaded with the instance.
- An fmlscript in `AutomatedTests` exercises it; pretty-print round trip preserves the syntax.

### CORE-F-2 — Remove or redefine the "default" deletion scheme of a concept  ·  `TODO`

**GitHub:** [openflexo-team/openflexo-core#118](https://github.com/openflexo-team/openflexo-core/issues/118)

**Problem.** `FlexoConcept.getDefaultDeletionScheme()` returns the first accessible deletion scheme, so which scheme is "the default"
depends on declaration order (and inheritance), and its intended semantics are unclear. The notion is not meant to be kept as is.

**Where it is used.**
- `unmatched: delete()` in an `end match` (`EndMatchActionNode.finalizeDeserialization()`).
- `FlexoConceptInstance.delete()`, hence the pruning of a behaviour's default matching set (`CORE-D-1`).
- `DeleteFlexoConceptInstance` when no deletion scheme is given.

**Why it matters.** A concept closed by an `end match` that declares several deletion schemes silently gets the first one — possibly
one that deletes federated artifacts instead of only releasing references. (`CORE-D-2`, fixed: `unmatched: method()`
no longer falls back on the first action scheme.)

**To decide.**
- Drop the notion: require an explicit deletion scheme wherever more than one is accessible (validation error), or
- Redefine it explicitly (e.g. an annotation marking the default deletion scheme), with a validation rule when it is ambiguous.
- What `FlexoConceptInstance.delete()` does when no scheme can be chosen.

**Related.** Fix together with `CORE-D-1` and `CORE-D-2` (see [`KNOWN_DEFECTS.md`](./KNOWN_DEFECTS.md)).

### CORE-F-5 — Single identifier token in the FML grammar  ·  `DONE`

**GitHub:** [openflexo-team/openflexo-core#119](https://github.com/openflexo-team/openflexo-core/issues/119)

**Problem.** `fml.sablecc` lexes three identifier kinds (`lidentifier`, `uidentifier`, `cidentifier`) and relies on the case of the
first letter to stay LALR(1). The distinction is uncomfortable (a one-letter type lexes as a constant, `cidentifier` matches the empty
string, `_FOO` is a constant) and leaks into the Java factories. Wanted: one `ident` token and a grammar that stays unambiguous.

**Findings (2.99).** Feasible: a prototype generates with 0 SableCC conflicts and parses the workspace corpus (532 `.fml`/`.fmlscript`)
exactly like the current grammar. It needs nine grammar changes, each removing a type-vs-expression ambiguity, and four of them change
the language: no `Type.method()` as a dedicated form (static call resolved semantically), casts written as `( expression )` checked
semantically (no generic/array casts, `(Foo) -x` not a cast), no assignment in call arguments (kept in `where`), `x = Foo` parsed as an
expression instead of a type, escaped identifiers as a single token.

**Deferred to 3.0**, together with the Java adaptation (~17 files in `fml-parser`, plus `fml-cli`).

**Taken up again (2026-11-23)** for 3.0. **Decided (2026-11-25):** all the language changes above are accepted; existing `.fml` are
migrated in the workspace only (no migration tool), the changes documented in the specification and the changelog. The prototype is
rebased on the 3.0 grammar (exceptions, `throws`, `try`): still 0 conflicts, corpus of 616 files parsed as by the current grammar,
and no binding or fml-cli command accepted today is rejected.

**Done (2026-11-25).** `fml.sablecc` has one `ident` token (0 conflicts); the Java side is adapted (fml-parser, fml-cli, the cast
printing of flexo-foundation). Decided with the user on the way:
- A cast to a type with arguments or wildcards is written `x as List<String>` (precedence of `instanceof`, any type, not in scripts,
  like `instanceof`); `(T) x` stays for a name. The normalized print uses `as` only for a type written with `<` or `?`, and parenthesizes
  an operand that has an operator of its own.
- `Foo.bar()` follows the rule of Java: a visible variable hides a type of the same name, otherwise the call is static. The decision
  is taken where the variables are known: again at the end of the parse of a unit (`BindingPathNode.reconsiderStaticCalls`, which
  keeps the parsed text), and at each validation of the path (`FMLBindingPath`), which covers scripts (a variable exists once
  assigned) and late-loaded units. The validation rule `VariableShouldNotHideAType` warns about such a variable.
- A receiver that is neither a variable nor a type is an unresolved variable (it was a static call on an unresolved type). The
  decision is taken again the other way at each validation: once no variable of that name is visible and the name resolves to a type
  of the unit (an import added afterwards), the call becomes static (`FMLBindingPath.reconsiderCallOnUnresolvedVariable`). For that,
  the typing space of a loaded unit (`FMLTypingSpace`) now looks in its Java imports, as the one of the parser does. A switch made at
  validation changes the shape of the path: its text is then the normalized one (an import alias is printed as the class name).
- Also lost, not used in the workspace: `(a)(b)` as a call, a generic iteration type in `assert (List<X> x : …)`, `(Foo()) x`,
  `x = A<B>` in a qualified argument, an array cast to a reference type.

Verified: fml-parser (TestStaticCallOrVariable, TestExpressionWithTypesParser, the `casts()` behaviour of TestExpressions.fml),
fml-cli-test (TestStaticCallOrVariable.fmlscript), flexo-foundation-test, the four modelers, formod, integration tests and the test
modules of the technology adapters: 0 failure (capella: CAPELLA-D-1 only, known before). Not measured: the cost, at parse time, of
looking up the receiver of every call on a dotted name as a type.

**Acceptance criteria.**
- `fml.sablecc` has a single identifier token; SableCC reports no conflict.
- The `.fml`/`.fmlscript` corpus and the fml-parser / foundation / modelers tests pass as before the change.
- Static calls, casts, and type-valued FML parameters are resolved by the semantic layer.

**Material.** Analysis, prototype grammar and experiment harness: [`fml-parser/doc/single-identifier/`](https://github.com/openflexo-team/openflexo-core/blob/3.0/fml-parser/doc/single-identifier/README.md).

### CORE-F-7 — Clabjects: a multi-level extension of FML  ·  `DEFERRED`

**GitHub:** [openflexo-team/openflexo-core#120](https://github.com/openflexo-team/openflexo-core/issues/120)

**Problem.** FML separates `FlexoConcept` from `FlexoConceptInstance`, so stacked type/instance levels (product model →
series → item, the two-level emulation of the FME, the MULTI process challenge) duplicate every notion. Wanted: a language,
an extension of FML sharing its grammar (FML itself unchanged), whose elements are clabjects (concept and instance at once).

**Current state.** Exploratory study only, nothing implemented. Directions taken: no mandatory potency (optional, decremented at each refinement
step), no declared levels;
progressive refinement with values inherited by delegation; `.fml.rt.xml` replaced by textual FML (instances only) as a
prerequisite, tracked by `CORE-F-27`, which blocks this entry. Analysis, examples, hard points and proposed path: [`design/clabjects.md`](./design/clabjects.md).

**To decide.** Valuation operator (`:=`), own features and optional classification, conflict rule shared with behaviours,
`select`/`match` semantics, deletion of an intermediate clabject, interoperability with FML.

**Acceptance criteria.** To be written per milestone (clabjects in the FME first). Textual FML@RT is `CORE-F-27`.

### CORE-F-10 — Decide the status of the specification against the implementation  ·  `TODO`

**GitHub:** [openflexo-team/openflexo-core#121](https://github.com/openflexo-team/openflexo-core/issues/121)

**Problem.** The specification (`spec/`) is ambiguous about what defines the meaning of a program. §1.4 makes the semantic analyzers
of fml-parser and the meta-model of flexo-foundation authoritative "for the meaning of an accepted program", while Appendix B lists
the places where that same implementation departs from the intended meaning, and §1.6 defines conformance "within the deviations
listed in Appendix B". So the implementation is both the reference and the thing judged against it, and a defect can end up
justifying itself. Raised by the external audit of the FML language of 2026-10-23 (its §4); left open on 2026-11-11 while its
defects were recorded (CORE-D-46 to CORE-D-55).

**Options.**
- The chapters are normative; the implementation is authoritative only where they are silent; Appendix B lists the departures,
  and conformance is defined without them.
- The implementation stays the reference; the chapters describe it, and Appendix B becomes a list of intended changes.
- Three explicit layers: normative semantics, known deviations of the implementation, guarantees left to technology adapters
  (identity, notification, failure) — the shape the audit recommends.

**Acceptance criteria.** §1.4, §1.6 and the introduction of Appendix B state one consistent rule; every Appendix B entry reads
as a departure from a stated rule, not as the rule.

### CORE-F-15 — Parameters of a behaviour with a cardinality (`String[0,*] platform`)  ·  `TODO`

**GitHub:** [openflexo-team/openflexo-core#21](https://github.com/openflexo-team/openflexo-core/issues/21)

**Problem.** `create(String id, String[0,*] platform, boolean deprecated, …)` is a syntax error at the `[` (`Syntax error: [38,27] expecting: identifier`).

**Verified (2026-11-17, branch 3.0).** The grammar gives a cardinality to properties only (`type cardinality? variable_declarator`);
`formal_argument` has none (`fml.sablecc`). A parameter cannot be a list or an array in that notation.

**Options.** (1) Accept `cardinality` on `formal_argument` as on properties. (2) Document `List<String> platform` as the way to pass several values
(probable workaround, not verified). (3) Keep as is and make the message say what is allowed.

**Acceptance.** A behaviour receiving several values can be declared and called, in textual FML, with a documented notation, and the pretty-print round-trips it.

**Original report** by `hibahnaini`, 2024-10-24 (issue openflexo-core#21):

> ![image](https://github.com/user-attachments/assets/7ea23ee0-e813-4610-bff6-24395557c592)
>

### CORE-F-17 — Align the syntax of `match` and `select`  ·  `TODO`

**GitHub:** [openflexo-team/openflexo-core#130](https://github.com/openflexo-team/openflexo-core/issues/130)

**Problem.** The two statements that look for instances of a concept do not read alike:

```
select Wrapper from (this) where (selected.name = "x", selected.age > 3)
match Holder in ms from this where (w = wr) unmatched: new Holder(wr)
```

- `select … where (…)` takes boolean expressions evaluated on `selected` (`where_clause`, an `argument_list`); `match … where (…)` takes
  `property = value` pairs (`qualified_where_clause`, a `qualified_argument_list`), where the name on the left is a property of the matched
  concept, not an expression. `selected.w = wr` is a syntax error in a `match` ([`CORE-D-88`](https://github.com/openflexo-team/openflexo-core/blob/3.0/FIXED_DEFECTS.md), only the messages fixed).
- `in` and `from` do not follow the same shape (`select X from (e)` / `match X in ms from e`).
- The keywords differ in style: `begin match … ; match … unmatched: … ; end match …` against `select [unique] … from … where …`.

**Decisions (2026-11-18).**
- The `where` of `match` takes the forms of the `where` of `select`: expressions on `selected`, **any boolean expression**, not only
  equalities. The target notation is `where (selected.w == wr)`.
- The comparison is written with `==`, as in `select`: `=` is the assignment and reads wrongly as a test. The old `where (w = wr)` (and
  `selected.w = wr`) stays accepted, with a **deprecation warning** on the use of `=` in a `where`, in `match` and in `select`
  (a `SemanticAnalysisWarning`, with a fix that rewrites it to `==`). It is printed back as it was written until it is edited.
- Backward compatibility is kept, and **the existing `.fml` are migrated in parallel** (a script on the resource centers, run in dry mode
  by default, as `MigrateLegacyParametersNotation` for `CORE-F-14`: the model decides, the text is edited, no re-serialization).
- The `in` / `from` clauses and the keywords of the two statements are aligned too.

**Decision (2026-12-22).** `null` is a value like another: `selected.p == null` selects the instances whose `p` is `null`, as `p = null`
does since [`CORE-D-112`](./FIXED_DEFECTS.md). The two notations have the same meaning, so the migration is mechanical.

**Form of `match` (decided 2026-12-23).** `match` reads like `select`: `from` designates where the instance is looked
for, a matching set or a container according to its type.

```
MatchingSet<Badge> badges = begin match Badge from this;
match Badge from badges where (selected.member == m) unmatched: new Badge(m);
end match Badge from badges unmatched: delete();
```

The former `match X in set from container` and `end match X in set` stay accepted, with a deprecation warning. With `in`, the
`from` of a `match` is evaluated and has no effect (read in `MatchFlexoConceptInstance.execute()`, 2026-12-23): it only gives
the domain of the default matching set, when `in` is absent. `match X from e` already parses: the type of `e` decides.

**To settle.**
- The matching engine compares the values of properties (a key per instance, `MatchingSet.matchFlexoConceptInstance(criterias)`). Evaluating
  any expression on each candidate replaces that comparison: what it costs on a large set, and whether `==` equalities are still recognised
  to keep an index.
- Ambiguity of the legacy `where (w = wr)`: the left-hand side is a property name, not a path; `select … where (selected.name = "x")` with
  `=` was parsed and failed at run time ([`CORE-D-123`](./FIXED_DEFECTS.md)): since 2026-12-23 it is read as `==` in a
  condition, with the warning and its fix. `match` is left to do.
- Impact: grammar (`fml.sablecc`), `MatchActionNode` and the pretty-print, `MatchingCriteria` (the property name and the validation rule
  added by `CORE-D-88`), `MatchFlexoConceptInstance`, the FML specification (`openflexo-core/spec`) and the website guide.

**Acceptance criteria.** The same `where (…)` reads and behaves the same in `select` and in `match`; the existing `.fml` of the
repositories still load and are migrated (no `=` left in a `where`); the use of `=` is reported as deprecated (done for `select`, `CORE-D-123`); round trip of the pretty-print; tests on the matching engine unchanged in behaviour.

### CORE-F-18 — `new` resolves its container by climbing the containment tree  ·  `DONE`

**GitHub:** [openflexo-team/openflexo-core#131](https://github.com/openflexo-team/openflexo-core/issues/131)

**Problem.** With a VirtualModel `VM` holding `ConceptA`, which holds `ConceptB`, an instance can only be created from a container whose
type is exactly the applicable container of the concept: `a.new ConceptB()`, with `a` typed `ConceptA`. A bare `new X()` has no container in
the model; at run time the container is `this`, and the validation accepts it only when the applicable container of `X` is assignable from the
current concept, or the other way round. So, in the context of an instance of `ConceptB`, `new ConceptA()` and `new ConceptB()` are
rejected (`cannot instantiate X in C: X is not nested in C, use container.new X(...)`), although the host is unambiguous in the containment
tree. `p.new X()` is as strict: the type of `p` must be compatible as it is.

**Current semantics** (`CreationSchemePathElement`, openflexo-core `flexo-foundation`).
- Bare `new`: no container in the model; `this` at run time (`getBindingValue`).
- Validation (`checkBindingPathIsValid`): explicit parent, parent being a VirtualModel, bare `new` — three separate rules, none climbs.
- Run time (`FMLRTVirtualModelInstanceModelFactory.makeNewFlexoConceptInstance`): the container must be the VirtualModelInstance, or an
  instance whose concept is assignable to the applicable container.
- Related: `CORE-D-89` (concept inherited from a parent VirtualModel, same validation), `CORE-D-41`, `CORE-D-15`, `CORE-D-64`.

**Decisions (2026-11-18).**
- Starting point: the object designated by the container path (`p` in `p.new X()`), or `this` when there is none. It is itself a candidate.
- The containment chain is climbed (instance, its container, …, the VirtualModelInstance, a containing VirtualModelInstance); the **nearest**
  compatible ancestor hosts the new instance, with no ambiguity error. `new ConceptB()` in a `ConceptB` creates a sibling.
- The same rule applies to an explicit container and to the implicit one, and to the instantiation of a VirtualModel (`new MyVM()`): the nearest
  VirtualModelInstance compatible with the container VirtualModel; with none, the current behaviour (`rc` / `path` / `folder`) is kept.
- No change of syntax, grammar or pretty-print: a bare `new` stays bare, `this` is never added.
- A program valid today keeps its meaning (the starting point is tried first).
- Specified in a dedicated page of the FML specification, `spec/14-instantiation-and-containment.md`; §9.7, §7.6, §13.2 and the chapter 5
  point to it.

**Settled while implementing (2026-11-18).**
- Static check on the declared type, run-time climb on the dynamic type: a sub-concept may match nearer, which is accepted; the static check is
  lenient for a behaviour of an ancestor (the model climbed is a parent of the declaring model, the concept of the starting object a parent of the
  container concept), and the run time decides.
- A virtual model that declares a container model needs a hosting model instance (`FMLResolutionError` otherwise): `rc` / `path` / `folder` apply
  only to a model with no container model, which does not climb.
- An event and an exception follow the rules of the other concepts: nested ones climb to an instance of their container concept, root ones to the nearest model instance that declares them, which is their source. Their instances are signals: they are not stored in their host.
- An `unmatched: new X()` is evaluated from `this`, not from the `from` container of the `match` (unchanged by this change).
- A nested concept created by a bare `new` from a behaviour of the model is now an invalid binding (it used to run, with no container).
- `CORE-D-89` is fixed by the same climb (`AutomatedTests/CORE-D-89.fmlscript`).
- Left out: `FMLRT::NewFlexoConceptInstance` / `AddFlexoConceptInstance` keep an exact container; a test with a declared type that differs from the
  run-time type; a test of a saved and reloaded instance.

**Acceptance criteria.** In the context of a `ConceptB`: `new ConceptA()` hosts under the VirtualModelInstance, `new ConceptB()` creates a
sibling, `p.new ConceptA()` with `p` typed `ConceptB` is valid; the nearest ancestor wins when a concept can contain itself; a concept with no
reachable container is rejected with a message naming the types climbed; round trip of the pretty-print unchanged; a saved and reloaded
instance keeps its container; the existing `.fml` and the tests of `fml-cli-test`, `flexo-foundation-test` and `fml-parser` unchanged in behaviour.

### CORE-F-20 — Lambda expressions in FML  ·  `TODO`

**GitHub:** [openflexo-team/openflexo-core#140](https://github.com/openflexo-team/openflexo-core/issues/140)

**Problem.** FML has no way to write an anonymous function. Behaviour that depends on a small piece of logic (a predicate, a key
extractor, a callback) must either be hard-wired into a dedicated construct such as `select … where`, or be written as a named behaviour
and referred to by name. The language therefore cannot express, at the point of use, "apply this computation to each element" or "call
this when it is done", and cannot pass logic as a value to a behaviour or to a technology-adapter action.

Verified on the current `3.0` branch: `fml.sablecc` has no lambda syntax and no function type, and no existing backlog entry covers it.

**Goal.** Integrate lambda expressions into FML: an anonymous function that can be written inline, typed, evaluated, and passed or
stored like any other value.

**Open questions.** Nothing is decided yet; the design is part of this entry.
- Scope: expression lambdas only (`x -> x.age > 18`), or also block lambdas with several statements and `return`? Must this live in FML
  only, or also in Connie expressions (in which case a linked `CONNIE-F-` entry is needed)?
- Use cases to cover first: predicates and mappers over collections (`select … where`, filter, map, sort), callbacks passed to
  behaviours or technology-adapter actions, function-typed variables and properties.
- Syntax: Java-like `(a, b) -> expr`, or another form. Must not clash with existing tokens of `fml.sablecc`.
- Typing: explicit or inferred parameter types; a function type in the FML type system, or reuse of Java functional interfaces with
  implicit conversion; inference of the return type.
- Capture: access to the variables, parameters and `this` of the enclosing behaviour; read-only or read/write.
- Runtime errors: a failure inside a lambda should follow the rules of `CORE-F-11` (FML stack frames, `FMLFailureTunnel` where a
  signature cannot declare the exception).
- Persistence: a PAMELA entity for the lambda, and a stable round trip parse → pretty-print → parse.
- Tooling: FML editor support (colouring, completion, validation) in this entry or a follow-up.

**Acceptance criteria** (to be refined once the design is chosen).
- The grammar parses lambdas and the generated parser is regenerated.
- A lambda evaluates correctly, with its captured variables.
- Parameter and return types are checked, and a binding with a type error is reported as invalid.
- The pretty-print round trip is stable.
- An `fmlscript` test proves a representative example by running it.
- Failures raised in a lambda carry their FML stack.

**Related.** `CORE-F-11` (typed FML runtime errors).

### CORE-F-21 — Anonymous element in the where clause of select, fetch requests and match  ·  `TODO`

**GitHub:** [openflexo-team/openflexo-core#141](https://github.com/openflexo-team/openflexo-core/issues/141)

**Problem.** In the `where` clause of a `select`, of a fetch request or of a `match`, the element being tested is designated by a predefined variable named `selected`:

    select Foo from (container) where (selected.name == "x")

The name is not discoverable. Nothing in the text introduces it: it denotes the lexical context of the candidate element being tested, and an author has to know it by heart. It reads as an ordinary variable while it is not one.

Verified on the current `3.0` branch: `selected` is a binding variable created by `FetchRequestConditionSelectedBindingVariable` and `MatchConditionSelectedBindingVariable` (flexo-foundation), typed by the fetched type or by the matched concept. The grammar of the clause is `where_clause = kw_where l_par argument_list? r_par` (`fml.sablecc`). The test and example `.fml` files use `where (selected.name = "toto")` throughout.

**Goal.** Let the author write the condition without naming the element: an anonymous way of referring to the candidate, so that nothing has to be guessed.

**Decisions (2026-12-23).**
- The anonymous reference is a leading dot: `where (.name == name)`, in the `where` of `select`, `match` and `begin match`.
  No bare property name, which would be ambiguous with a variable of the same name.
- It is optional: `selected` stays valid, without warning, and remains the way to designate the element itself
  (`selected instanceof Association`).
- What the author wrote is kept. Text that Openflexo writes itself uses the short form.

**Prototype (2026-12-23).** `candidate_dot`, a token that `CustomLexer` makes of a dot which begins an expression: no grammar
conflict, and the text written is kept. It is accepted inside the `where` of a `select` or `begin match` and in the text of a condition
read alone, not elsewhere. A cast of the candidate is written `(T)(.name)`: `(T) .name` is the member `name` of `T`. Left to do:
- error messages name the internal token; scripts do not accept the form; keywords after the dot are refused;
- text written from the model still says `selected.name`;
- `match` does not use it yet, completion, specification.

**Open questions** (those not settled by the decisions above).
- Syntax of the anonymous reference: a leading dot (`where (.name == "x")`), a bare property name (`where (name == "x")`, resolved on the candidate type), or another form. How is a leading dot disambiguated in the grammar, and how does a bare name interact with variables of the enclosing behaviour that have the same name?
- Compatibility: does `selected` remain valid, or is it deprecated with a migration message (as `=` is in `CORE-F-17`)? Are the existing `.fml` migrated?
- Scope: `select` and fetch requests only, or also `begin match … where`? The left-hand side of a `match` where is already a property of the matched concept (`where (w = wr)`), which this must not break.
- Nesting: how to designate the outer candidate when a `where` contains another `select` (keep `selected` as the explicit name, or bind the anonymous reference to the nearest one).
- Lexical context: `this`, parameters and local variables must stay accessible inside the clause.
- Tooling and documentation: completion of the candidate's properties after the dot in the FML editor, and the page of the FML specification that describes `where`, in this entry or a follow-up.

**Acceptance criteria** (to be refined once the design is chosen).
- The grammar parses the anonymous form; the generated parser is regenerated.
- The anonymous reference is resolved on the type of the candidate, and an unknown property is reported as an invalid binding.
- The existing form with `selected` keeps its meaning, or is deprecated with a documented migration, as decided.
- The pretty-print round trip is stable.
- An `fmlscript` test proves select, fetch request and match examples by running them.

**Related.** `CORE-F-17` (align the syntax of `match` and `select`), which changes the same `where` clause.

### CORE-F-22 — Evaluate edition actions as expressions of the FML grammar  ·  `TODO`

**GitHub:** [openflexo-team/openflexo-core#142](https://github.com/openflexo-team/openflexo-core/issues/142)

**Problem.** In the FML grammar, an edition action is not an expression. The actions (`TA::Action(...)`, `select`, `delete`, `connect`, `log`, `fire`, `notify`, `begin match` / `match` / `end match`) belong to a separate production, `fml_action_exp`, and are accepted only in a few places: as the right-hand side of an assignment, as the initializer of a variable, after `return`, as the iterated collection of `for (T x : …)`, and as a statement on their own. They cannot be composed with the rest of an expression, and cannot be an element of a binding path.

Verified on the current `3.0` branch: `fml.sablecc` declares `fml_action_exp` apart from `expression`. In the expression grammar, `new_instance` is accepted, but the alternative `{fml_action_expression} fml_action_exp` is present and commented out. The reason it was disabled has not been established.

**Goal.** Evaluate whether an edition action can be a valid expression, composable as a `BindingPathElement`, instead of being handled as a separate category, and decide whether to do it.

This is an evaluation entry: the expected result is a decision backed by a study, then, if the answer is yes, follow-up entries for the work. The potential impact is large.

**Open questions.** Nothing is decided yet.
- Motivation and use cases: what expressions should become writable (composing a result, passing an action as an argument, simplifying the model with one hierarchy instead of two). A before/after FML example is to be written.
- Scope: all actions, or only those that produce a value (technology adapter actions, `select`, `new`). Do the purely imperative ones (`log`, `fire`, `notify`, `delete`, `connect`, `match`) remain statements?
- Metamodel: does `EditionAction` become a `BindingPathElement` (a change that reaches flexo-foundation and Connie), or does only the grammar change while the model stays as it is?
- Evaluation semantics: an expression can be evaluated several times (listeners, validation, type checking) while an action has side effects (creation, deletion). How is an unwanted execution avoided?
- Impacts to inventory: LALR(1) conflicts in the grammar, the pretty-print, persistence, validation and type inference of an action, the FML editor, `fml-cli`, the technology adapters (about 66 actions), and the migration of existing `.fml`.
- Whether the change is breaking for existing FML.

**Acceptance criteria.**
- A report that states the feasibility, the options and a recommendation, with the list of impacts above filled in.
- A prototype grammar that generates with no SableCC conflict and parses the corpus of `.fml` and `.fmlscript` files of the workspace as before, or the reasons why it cannot.
- A decision recorded in this entry (go, no-go, or a scoped subset), with the follow-up entries created for the work.

### CORE-F-23 — Generics in FML (type parameters on concepts, models and behaviours)  ·  `TODO`

**GitHub:** [openflexo-team/openflexo-core#143](https://github.com/openflexo-team/openflexo-core/issues/143)

**Problem.** FML can use parameterized types that come from Java (for example `MatchingSet<Target>`), but it cannot declare type parameters of its own. A concept, a virtual model or a behaviour cannot be written once and reused for several types: a reusable container, a patron of modeling or a helper has to be duplicated for each type, or typed loosely.

Verified on the current `3.0` branch: the grammar reads type arguments in a type (`type_arguments`, `<…>`), but no production declares a type parameter on a concept, a model or a behaviour, and no existing backlog entry covers it.

**Goal.** Bring the notion of generics to FML, with a Java-like syntax, at three levels:
- a FlexoConcept: `concept Box<T> { T content; }`;
- a VirtualModel;
- a behaviour: `<T> T first(List<T> l)`.

Motivations: reusable typed containers and collections; a generic concept specialized by inheritance (`concept IntBox extends Box<Integer>`); typing of `select` and `match` over a type variable; reuse of modeling patterns.

The syntax must stay compatible: existing FML keeps its meaning and is not migrated.

**Open questions.** The design is part of this entry.
- Syntax details: bounds (`T extends Foo`), several parameters, wildcards, explicit type arguments at a call (`this.<String>first(l)`) versus inference only.
- Resolution: erasure as in Java, or a type that exists at run time. Is `Box<String>` a distinct concept or an instantiation of the same one? What does `new Box<String>()` create and how is it persisted?
- Typing: how Connie types a path through a type variable, inference of the type arguments, and the validation of a binding that uses `T`.
- Interaction with the existing constructs: inheritance (`extends Box<Integer>`), containment, `select … from`, `match`, behaviour overriding and overload selection, property cardinality (`T[0,*]`).
- Impacts to inventory: PAMELA metamodel of concepts and types, the pretty-print and its round trip, persistence, validation, the FML editor (completion, display), `fml-cli`, technology adapters, and the interaction with the grammar changes tracked in other entries.

**Acceptance criteria** (to be refined once the design is chosen).
- The grammar parses type parameters on a concept, a model and a behaviour, and existing FML parses as before.
- A generic concept can be instantiated with a type argument, specialized by inheritance, and its type variable is checked in bindings.
- A generic behaviour is called with inferred type arguments, and a type error is reported as an invalid binding.
- The pretty-print round trip is stable.
- A generic concept and its instances survive a save and a reload.
- `fmlscript` tests prove representative examples by running them.

### CORE-F-24 — Generalise listen to notifications from technology adapter resources  ·  `TODO`

**GitHub:** [openflexo-team/openflexo-core#144](https://github.com/openflexo-team/openflexo-core/issues/144)

**Problem.** The `listen` behaviour only reacts to events of FML itself. `listen EventType from expression { … }` is implemented (`EventListener` in flexo-foundation, started by `FMLRunTimeEngine`, exercised by the `PingPong` model), but the expression after `from` must designate a `VirtualModelInstance`, and the events are `FlexoEvent`s declared in FML and raised with `fire`. FML cannot listen to a resource, nor to an object of a technology adapter, and therefore cannot react to a change that comes from outside FML.

Current semantics, verified in the code of the `3.0` branch: the received event is the variable `evt`; a listener matches its event type and its sub-types; every matching listener runs, even when another one fails.

**Goal.** Generalise `listen` so that a behaviour can react to notifications coming from resources of technology adapters (and their objects).

**Syntax sketches** (not prescriptive, to be discussed; it must be consistent with the rest of FML).

One listener per notification type, as today:

```
listen OWLClassAdded from myOntology {
    // some code
}
```

One block per listened object, dispatching on the notification type:

```
listen myOntology {
    OWLClassAdded classAdded :
        // some code
        log "New class : " + classAdded.owlClass;
        break;
    ResourceChanged event : {
        // some code
    }
}
```

A variant of the second one close to `catch (Type name) { … }`, since FML has neither `switch` nor `break`:

```
listen myOntology {
    on (OWLClassAdded classAdded) {
        log "New class : " + classAdded.owlClass;
    }
    on (ResourceChanged event) {
        // some code
    }
}
```

**Questions to be discussed.**
1. **Declaration of notification types.** How does a technology adapter declare the notification types it emits, and attach them to some of its resources (or objects)? What data does each type carry? Are they `FlexoEvent`s, with a hierarchy (`OWLClassAdded` a sub-type of `ResourceChanged`)?
2. **Several matching notifications.** What happens when one change on a resource matches several handled types, for example `ResourceChanged` and `OWLClassAdded` on an ontology? All of them run (current behaviour between listeners), only the most specific one, or the first in textual order? Is `break` needed, and in which order are they run?
3. **Notification variable.** How is a local variable declared that represents the notification and its data? Today it is implicitly named `evt`.

**Other open questions.**
- Listened objects: which first (a resource and its life cycle, a technology adapter object such as a cell, an XML element or a diagram shape, a `FlexoConceptInstance`). A before/after FML example is to be written.
- Event mechanism: whether `listen` relies on the `PropertyChangeSupport` of the objects (`FlexoObservable` is to be deprecated).
- Syntax: whether `listen EventType from expression` stays valid for a non-FML object, and whether a generic "property of this object changed" event is needed.
- Life cycle: when listening starts and stops (registration of the instance, load or unload of the listened resource, release), and how leaks of listeners are avoided.
- Threading: events of an adapter often arrive from another thread (for example the directory watcher). On which thread the behaviour runs, and how events are serialized.
- Runtime errors: a failure inside a listener should follow the rules of `CORE-F-11` (`EventListenerFailedException`, reported once).
- Tooling: editor support and validation of the listened type and event.

**Acceptance criteria** (to be refined once the design is chosen).
- `listen` accepts an object that is not a virtual model instance, as decided, and existing `listen` over a virtual model instance keeps its behaviour.
- A change on the listened object, including one made outside FML, runs the behaviour with the received event.
- Listening stops when the instance or the listened object is released, and leaves no listener behind.
- A failure in the behaviour is reported as an FML error with its stack.
- The pretty-print round trip is stable.
- A technology adapter test proves a representative example by running it.

### CORE-F-25 — Declarative form of FML: inferred concepts maintained by rules  ·  `TODO`

**GitHub:** [openflexo-team/openflexo-core#145](https://github.com/openflexo-team/openflexo-core/issues/145)

**Problem.** To federate two models, FML requires writing the life cycle of the federated instances by hand, in an imperative behaviour. The two models need not be FML models: each can be a resource of any technology adapter. In the example below, `Model1` is a model of one technology adapter, whose elements of type `Foo1` can be fetched, and `Model2` a model of another technology adapter (possibly the same one), whose elements are of type `Foo2`:

    model FederatedModel {
        Model1 model1;      // model slot: a resource of a technology
                            // adapter, holding Foo1 elements
        Model2 model2;      // model slot: a resource of a technology
                            // adapter, holding Foo2 elements

        synchronize() {
            MatchingSet ms = begin match FederatedConcept from this;
            for (Foo1 foo1 : select Foo1 from model1) {
                …
            }
        }

        concept FederatedConcept {
            Foo1 foo1;      // an element of model1
            Foo2 foo2;      // an element of model2
        }
    }

The author has to say how the instances are created, matched, and deleted (`begin match`, `match … unmatched`, `end match`, called from `synchronize()`), although what is wanted is only a statement of when two elements correspond.

Verified on the current `3.0` branch: the grammar and the runtime have no declarative form. Matching exists only as the imperative statements `begin match` / `match` / `end match`, run by a behaviour called explicitly. No existing backlog entry covers it.

**Goal.** A declarative form of FML, in which the author writes rules, and the platform maintains the instances. The author does not manage the life cycle of the instances of the virtual model explicitly.

Intended shape (the syntax is a proposal, not decided), with the same `Model1` (elements `Foo1`) and `Model2` (elements `Foo2`):

    model FederatedModel {

        Model1 model1;      // a resource of a technology adapter,
                            // holding Foo1 elements
        Model2 model2;      // a resource of a technology adapter,
                            // holding Foo2 elements

        inferred concept FederatedConcept {
            Foo1 foo1;      // an element of model1
            Foo2 foo2;      // an element of model2
        }
        from (foo1 in model1, foo2 in model2)
        where (similarity(foo1, foo2) >= 0.95);

        double similarity(Foo1 t1, Foo2 t2) {
            return …;
        }
    }

An instance of `FederatedConcept` stands for a pair of elements, one `Foo1` taken in `model1` and one `Foo2` taken in `model2`, for which the rule holds. The roles `foo1` and `foo2` designate those elements.

**Open questions.** Nothing else is decided; the design is part of this entry.
- Keyword and syntax of the rule (`inferred` is the working name).
- Sources of the rule: the elements come from model slots of any technology adapter, not only from FML models. How `from (… in …)` enumerates them (the fetch requests of the adapter, as in `select Foo1 from model1`), and how the types `Foo1` and `Foo2` are resolved when the two models belong to different adapters.
- Semantics: one instance per tuple of the `from` clause that satisfies `where`. What happens when the condition stops holding or an element disappears (the instance disappears?).
- When rules apply: on demand, at each `synchronize()`, or reactively at each change of a source model. A reactive rule depends on the changes that an adapter reports (see `CORE-F-24`).
- Joins and ambiguity: an element with several candidates (similarity threshold), the choice rule (best candidate, one-to-one assignment), and elements with no match (partial instance, outer join, none).
- Scope beyond instance creation: derived properties, propagation of values between the two models, deletion rules.
- Relation with the existing engine: syntactic sugar compiled to `begin match` / `match` / `end match` and `synchronize`, or a new engine. Interaction with `CORE-F-2` (default deletion of a concept).
- Persistence: inferred instances saved with the virtual model instance, or recomputed at load.
- Expressions: the names introduced by `from (… in …)`, the call of behaviours of the model in `where`, and the alignment with the `where` of `select` and `match` (`CORE-F-17`, `CORE-F-21`).
- Impacts to inventory: grammar and pretty-print, PAMELA metamodel, validation, the FML editor, and runtime errors (`CORE-F-11`).

**Acceptance criteria** (to be refined once the design is chosen).
- The grammar parses the declarative rule, and existing FML parses as before.
- For two source models of technology adapters, the inferred instances are created, updated and deleted according to the rule, with no hand-written life cycle.
- A rule written declaratively gives the result of the equivalent imperative `begin match` code.
- The pretty-print round trip is stable.
- An `fmlscript` test proves a representative example by running it, including the disappearance of a source element.

### CORE-F-26 — Two serializations for an FML resource: single file or directory, promoted on demand  ·  `TODO`

**GitHub:** [openflexo-team/openflexo-core#146](https://github.com/openflexo-team/openflexo-core/issues/146)

**Problem.** An FML resource has a single serialization: a directory `xxx.fml/` that holds the file `xxx.fml` (and, when there is any, the resources it contains: `.fib`, `.inspector`, `Localized/`...). Even a model with nothing but its own text needs a directory and a file of the same name, which is heavy for the simplest models: more entries in the repositories, and a layout that is harder to read and to handle with ordinary tools.

Verified on the current `3.0` branch: `CompilationUnitResourceFactory` accepts as a valid artefact only a readable directory whose name ends with `.fml` and that holds its main file `xxx.fml` (`hasArtefactForm`, `hasMainFile`), and builds a directory-based IO delegate (`makeDirectoryBasedFlexoIODelegate`). A plain file `xxx.fml` is not recognized as a resource. No existing backlog entry covers it.

**Goal.** Allow an FML resource to be serialized in two forms:
- a directory `xxx.fml/` with the file `xxx.fml` and its possible content (the current form);
- a plain file `xxx.fml`, when the resource has nothing else.

The plain form can be extended to the directory form on demand, when the resource gets content of its own. The motivation is simplification.

**Open questions.** Nothing is decided yet; the design is part of this entry.
- Detection: a file and a directory `xxx.fml` cannot share a folder. The rule that tells the two forms apart, and what happens to a file `xxx.fml` found next to a directory `xxx.fml/` (conflict, priority, error).
- Promotion: when the plain form becomes a directory (at the creation of the first piece of content, by an explicit action, or both), and whether the conversion is automatic and transparent (the file moved to `xxx.fml/xxx.fml`).
- Demotion: whether a directory that has only its unit left goes back to a plain file, or the directory form is final once created.
- Default form of a new resource, and whether existing resources are migrated or left as they are.
- Impacts to inventory: the IO delegate and the detection of a valid artefact, the identity of the resource (its URI must not change), the loading of contained resources, saving and renaming, resources in a jar (`DirectoryBasedJarIODelegate`), the directory watcher, the tools (`fml-cli`, the editor, importers), the resources of technology adapters, and the tests.
- Compatibility: existing projects in directory form stay readable; whether a client that only knows the directory form must be able to open a project that uses the plain form.

**Acceptance criteria** (to be refined once the design is chosen).
- A plain file `xxx.fml` is loaded as an FML resource, with the same URI and the same behaviour as the directory form.
- Adding content to a plain-file resource turns it into the directory form without changing its identity or breaking references to it.
- Existing directory-form resources load and save as before.
- A resource of either form is correctly found, loaded, saved, renamed and unloaded from a directory resource center and from a jar.
- Tests cover both forms and the promotion.

### CORE-F-27 — Textual serialization of FML instances (FML@RT) in FML syntax, replacing .fml.rt.xml  ·  `TODO`

**GitHub:** [openflexo-team/openflexo-core#147](https://github.com/openflexo-team/openflexo-core/issues/147)

**Problem.** FML instances (a `VirtualModelInstance` and its `FlexoConceptInstance`s) are stored in `xxx.fml.rt/xxx.fml.rt.xml`, a PAMELA XML serialization (`FMLRTVirtualModelInstanceResource`, `FMLRTVirtualModelInstanceModelFactory`). It cannot be read, diffed or edited by hand: one element per `ActorReference`, instances known only by their `flexoID`, references written as `objectReference="…lineL2.fml.rt#FLX_2"`, and about twenty technology-specific reference kinds (`XMLObjectActorReference`, `XLSObjectActorReference`, `ModelObjectActorReference`…), each with its own attributes. Types are written in textual FML while their instances are not.

**Goal.** Serialize FML instances in FML syntax, in files that hold instances only (the types stay in the `.fml`). The same grammar (`fml-parser/src/main/sablecc/fml.sablecc`) is used, with only what is needed added: an entry point for an instance unit, an instance literal, and `:=` to value a property, a role or a model slot. It is independent of `CORE-F-7` (clabjects), which it blocks: an `instance` is a clabject at the leaf, so this entry must close no door to `CORE-F-7` without anticipating it beyond that. Sketch on `digital-twin-demo` (`INSTANCES/lineL2.fml.rt`):

```fml
instance lineL2 : ProductionLine {
    ligneXml    := XML::Model(uri="http://openflexo.org/digital-twin-demo/production-line.xml");
    maintenance := FMLRT::Reflected(uri="http://openflexo.org/digital-twin-demo/maintenance.xlsx");

    instance DEP01 : Equipment #FLX_6 {
        xmlElement    := XML::Ref(path="/0/1");
        assetRecord   := maintenance.AssetRecord[5];
        readings      := maintenance.Reading[2, 9, 15, 17, 24, 30, 32, 39, 45, 48];
        interventions := maintenance.Intervention[4];
    }
    instance link1 : MaterialLink #FLX_80 {
        source := EQ2;
        target := EQ3;
    }
}
```

**Proposed (to confirm in the design).**
- Literals and references only in an instance file: nothing is evaluated at load time.
- A readable name per instance for references, plus a stable identifier (`#FLX_6`) since other resources (diagrams, FME) point to FCIs by `flexoID` / URI. A name generated from a key property is only a label: a derived key may be known only once a model slot is bound.
- A generic reference form `Slot::Ref(args)`, parsed as is and handed over to the technology adapter, so that the grammar does not change for each adapter.
- A two-pass resolution for forward references, as the parser already does for types (`unresolvedTypes`).
- Files owned by the machine: formatting and comments are not preserved when the run time rewrites them.

**Open questions.**
- Inventory of what a `.fml.rt.xml` really holds: VMI, FCIs, all `ActorReference` kinds of all technology adapters, model slot instances, containment, enum values, multiple roles, `JavaActorReference` (how to write an arbitrary Java value as text).
- Grammar entry point (next to `CustomLexer.EntryPointKind` CompilationUnit / Binding / Command / Script), read and write paths, where each technology adapter contributes its reference literal.
- Coexistence with the XML form during the migration (read both, write text only?), and the converter of existing files, on the model of the `.fml.xml` → FML converter (which only runs in file-based resource centers, not in jars).
- Performance: parse and semantic analysis against the PAMELA XML reader, on a VMI with thousands of instances.

**Acceptance criteria** (to be refined once the design is chosen).
- Every `.fml.rt.xml` of the workspace (11 under `src/`, in `digital-twin-demo` and `multi-process-challenge` among others) converts to the textual form and back without loss.
- The tests of `digital-twin-demo` and `multi-process-challenge` stay green when reading the converted files.
- Other resources still resolve their references to FCIs after conversion.
- Saving an instance writes the textual form; a project in the XML form stays readable.
- A measure of load time on a large VMI is recorded, compared with the XML form.

**Related.** Blocks `CORE-F-7`; design and examples in [`design/clabjects.md`](./design/clabjects.md) §7.

### CORE-F-29 — Error-tolerant and incremental parsing and compilation of FML  ·  `TODO`

**GitHub:** [openflexo-team/openflexo-core#149](https://github.com/openflexo-team/openflexo-core/issues/149)

**Problem.** The FML parser analyses a whole file or nothing. A single syntax error aborts the analysis: the compilation unit that results is empty, and a unit with nothing in it reports no validation error at all. The rest of the file, which is correct, is lost for every tool that needs it (the editor, the completion, the language server). And each change makes the whole file to be parsed and compiled again, even when only one method has changed.

Verified on the current `3.0` branch: the parser is generated by SableCC from `fml.sablecc` and works on a whole file; a `ParserException` stops the analysis and leaves an empty compilation unit. `fml-parser` has `FMLCompilationUnitParser`, `FMLExpressionParser`, `DetachedBindingAnalyzer` (analysis of a binding on its own) and `FragmentManager` (pretty-print that keeps the text); the editor parses the text again and merges the result into the model with `updateWith()`. No existing backlog entry covers error-tolerant or incremental parsing.

**Vocabulary** (to settle the terms of this entry).
- Error-tolerant (resilient) parsing: produce a usable tree in spite of a syntax error, by resynchronizing after it.
- Incremental parsing: analyse again only the part of the text that changed.
- Incremental compilation: redo the semantic analysis (typing, binding resolution) only for what changed.
- Island parsing (structure first): recognize first the skeleton of a file (declarations, boundaries of the methods), then analyse the body of each piece on demand.

**Goal.** Parse quickly the structure of an FML file so that the compiler can be used on a single piece (a method, for example), and so that the parts of a file that are correct can still be used when another part has a syntax error. This also opens the way to an optimization of the compilation: only what has changed is compiled again.

**Open questions.** Nothing is decided yet; the design is part of this entry.
- Priorities: error tolerance (editor, completion, language server), compiling a single piece, or the optimization by partial recompilation; and in which order.
- Mechanism: error recovery in the SableCC grammar, a first pass for the structure and an analysis of each body on demand, a replacement of the parser generator, or another approach.
- Error model: whether a piece in error appears in the model (a node that holds its text and its messages) so that the rest stays usable, and what `updateWith()` does then.
- Impacts to inventory: grammar and generation, `FragmentManager` and the pretty-print, the PAMELA model (error nodes), validation (an error node must not be validated as correct code), `updateWith()`, the editor, the completion (`UI-F-5`), the language server `fml-lsp`, the loading of resources, and performance (to be measured before the work).

**Acceptance criteria** (to be refined once the design is chosen).
- A file with a syntax error in one method gives a model that still holds the other declarations, and the error is reported with its position.
- A single method can be parsed and compiled on its own.
- A change in one method does not compile the others again, and this is shown by a measure.
- A file without error gives the same model as before, and the pretty-print round trip is unchanged.
- Tests cover a file with errors at several places, and the editor and the language server keep working on it.

---

## Container-based user interfaces

### CORE-F-4 — Renaming a concept orphans the components named after it  ·  `DONE`

**GitHub:** [openflexo-team/openflexo-core#122](https://github.com/openflexo-team/openflexo-core/issues/122)

**Problem.** A concept finds its user interface and its inspector in the `Xxx.fml/` container of its VirtualModel by
naming convention: `<ConceptName>.fib`, `<ConceptName>.inspector` (`FlexoConcept.getUIComponentResource()` /
`getInspectorComponentResource()`). Renaming the concept renames neither file, so the concept silently loses both, and
the files stay in the container, driven by nothing. A component named by an explicit `@UI("…")` / `@Inspector("…")`
annotation survives the rename.

**Why it matters now.** The free modelling editor generates one `.inspector` per concept it creates, by convention
(`FMEInspectorGenerator`). FME itself offers no rename, but the FML editor does, on any concept.

**Resolution (2026-09-29).** The naming convention is kept only as a permanent, read-only fallback for components
created before this change; going forward, resolution is meant to rely on the annotation alone.
- `CreateFIBComponent` / `CreateInspector` (openflexo-ui/fml-gina-extension) now ALWAYS write an explicit
  `@UI`/`@Inspector` annotation for a component they create - the default variant when the wizard's "declare as a
  named variant" box is left unchecked, the chosen key otherwise - instead of only when that box was checked. A
  component created from now on can never be orphaned by a later rename.
- `FlexoConcept.freezeConventionalUIComponentNames()` (flexo-foundation) is the fixup for everything created
  before this change: called by both rename actions - `RenameFlexoConcept` (a nested concept) and
  `RenameCompilationUnit` (the VirtualModel itself, which IS a FlexoConcept and gets its own view the same way) -
  BEFORE the name actually changes, it writes an explicit annotation naming whatever the naming convention alone
  currently resolves, and is a no-op for a concept that already declares one. Covered by
  `TestContainerUIComponents.test10FreezeWritesAnAnnotationOnlyWhereTheConventionResolves` (the mechanism) and
  `TestRenameFlexoConcept` (end to end, both actions).
- **Known gap, out of scope:** `fml-lsp`'s `RenameProvider` renames by pure text substitution and never touches the
  model, so a rename issued through the LSP does not go through the freeze either.
- **Test note, not a defect:** `TestRenameFlexoConcept`'s `RenameCompilationUnit` case only asserts the freeze,
  not the action's overall success. `TestContainerUI.fml` is loaded from `flexo-test-resources`' packaged JAR
  (as documented in this repo's `CLAUDE.md`), and `InJarIODelegateImpl.hasWritePermission()` always answers
  false, so `FlexoResourceImpl.setName()` correctly refuses to rename it - `DirectoryBasedIODelegate.rename()`
  (where the earlier draft of this note wrongly placed the cause) is never even reached. The freeze already ran
  by then regardless, which is the only thing CORE-F-4 depends on.

**Acceptance criteria.**
- After renaming a concept that has a conventional `.fib` and `.inspector`, both still resolve, from memory and after
  reloading. — met via the freeze, for any rename that goes through `RenameFlexoConcept`/`RenameCompilationUnit`.
- No component is left in the container that nothing resolves to. — met the same way.

---

## User interface

### CORE-F-6 — Additive inspector inheritance along the FlexoConcept hierarchy  ·  `DONE`

**GitHub:** [openflexo-team/openflexo-core#123](https://github.com/openflexo-team/openflexo-core/issues/123)

**Problem.** The inspector of a concept is a `Xxx.inspector` component of its container. Resolution
(`FlexoConceptImpl.getContainedComponentResource`) kept ONE component — the concept's own, else its most specialized
parent's — so a concept with an inspector hid its ancestors', where the deprecated `FlexoConceptInspector` mechanism
(`appendInspectorEntries`) recursed on the parents first. In formod, 12 concepts declare an inspector while an ancestor does
too (`FunctionalGoalGR` lost the goal name and description of `GoalGR`).

**Decision (2026-10-08).** Additive: an instance shows the inspectors of its whole hierarchy, ancestors first, then its
own; the `index` of the widgets orders them, and the tabs of the same `name` are merged (see Known limits for the tab rules).

**Done.**
- `FlexoConcept.getOwnInspectorComponentResource()` / `…FlexoResource()` (what a concept contributes by itself),
  `getInspectorComponentResources()` / `…FlexoResources()` / `getInspectorContributingConcepts()` (the hierarchy, most
  general first, each ancestor once, several parents walked depth first). `getInspectorComponentResource()` keeps its
  meaning ("the" component) and its Javadoc says how the two differ.
- `ModuleInspectorController.mergeContainerInspectors`: a single component is merged as before; several are composed into
  tabs by `FIBContainer.append`, each widget bound to the instance's concept; a widget named like an ancestor's
  replaces it. The cache (`containerComponentsOfInspectors`, `isStale`, `listenToContainerComponent`,
  `dropInspectorsBuiltFrom`) tracks the components of the whole hierarchy: saving an ancestor's `.inspector` drops its
  descendants' cached inspectors.
- GINA: `FIBContainer.append` did not honour its own documented policy. A widget with no index was put BEFORE the
  existing ones, and on equal positive indexes the appended widget came BEFORE the existing one — a descendant ended up
  before its ancestor. Now: no index = after the last unindexed/negative one; equal index = after the existing one.
  `TestAppendIndexOrdering` (gina-core).
- Index convention: label and widget share `depth * 100 + position`; documented in `migrate-fml-serialization` (Step 2e)
  and `write-gina-component`. `legacy_inspectors_to_container.py` writes it, `index_container_inspectors.py` retrofits
  existing files; the 52 inspectors of formod-rc were retrofitted.
- Tests: `TestContainerUIComponents` (resolution), `TestContainerInspectors` (composition, bindings, cache),
  `TestAppendIndexOrdering`, `FormodInspectorsTest`; fixture `Insp*` concepts in `TestContainerUI.fml`.

**Known limits.**
- Tabs: a component declaring SEVERAL tabs contributes each to the tab of the same `name` (merged, the most specialized
  `title` wins; a tab only one side has stays a tab of its own, ancestors' tabs first); a component declaring ONE tab or a
  plain panel (the generated inspectors) contributes to the FIRST tab, whatever its name. So a single-tab inspector that
  is meant to stay a separate tab next to its parent's cannot be expressed. Covered by `TestContainerInspectors` (21–25).
- Cloning a component rewrites the index of an unindexed widget that follows an indexed one in the file
  (`FIBContainer.updateComponentIndexForInsertionIndex`, an editing aid): write the widgets in sort order.
- `FIBContainer.reorderComponents` compares an index of 0 as equal to "no index", an inconsistent comparator.

**Verified** in the running application (formod, SysML/KAOS methodology, a FunctionalGoal selected), 2026-10-08.

### CORE-F-30 — One action creates a VirtualModel; technology adapters contribute templates  ·  `DONE`

**GitHub:** [openflexo-team/openflexo-core#153](https://github.com/openflexo-team/openflexo-core/issues/153)

**Problem.** `New > Virtual model` was a sub-menu holding one action per kind of VirtualModel: plain top-level and
contained (`CreateTopLevelVirtualModel`, `CreateContainedVirtualModel`), FML-controlled diagram
(`CreateFMLControlledDiagramVirtualModel`, diagram-ta), Hibernate mapping and JDBC federation (`CreateJDBCVirtualModel`,
`CreateJDBCMappingVirtualModel`, jdbc-ta). Each template re-implemented naming, URI, resource creation and validation
(`AbstractCreateNatureSpecificVirtualModel` duplicated the top-level action), and had its own wizard.

**Decision (2026-11-28).** The sub-menu goes: `New > Virtual model` is the top-level action on a folder and the contained
action on a compilation unit or on a VirtualModel (as the former template actions were). Both accept a *template* (`AbstractCreateVirtualModel.setTemplate`); the first step of their
wizard offers "Plain VirtualModel" or the applicable templates (the choice is only shown when there is one), and a chosen
template inserts its own steps before the generic properties / behaviours steps. The former template actions are deleted.

**Done.**
- Core: `VirtualModelTemplate<TA>` (`fml.action.template`), one instance per action holding the template's parameters:
  `isApplicable()`, `getSpecializedVirtualModelClass()`, `virtualModelNameChanged`, `isValid()` /
  `getConfigurationErrorMessage()`, `initialize(vm)` (before the generic steps) and `apply(vm)` (after them). A TA declares
  its templates with `@DeclareVirtualModelTemplates`; `AbstractCreateVirtualModel.getAvailableTemplates()` instantiates
  those of the activated TAs.
- UI: `TechnologyAdapterController.makeVirtualModelTemplateSteps(template, wizard)` (default: none),
  `VirtualModelTemplateStep` base of such steps, `Wizard.addStep(index, step)`;
  `AbstractCreateVirtualModelWizard.AbstractDescribeVirtualModel` holds the choice and inserts / removes the steps.
- diagram-ta: `FMLControlledDiagramVirtualModelTemplate` (new or existing diagram specification). jdbc-ta:
  `JDBCVirtualModelTemplate` (Hibernate mapping of the chosen tables) and `JDBCMappingVirtualModelTemplate` (contained only).
- Tests: `TestFMLControlledDiagramVirtualModelTemplate` (diagram-ta), `TestJDBCVirtualModelTemplate` and the migrated
  `TestCreateJDBCMappingVirtualModel` (jdbc-ta-test), FIB validation of the changed wizard steps.

**Resolution (2026-11-28).** Done in openflexo-core 75ecb9be4, openflexo-ui 1d39108, openflexo-diagram 48673d9,
openflexo-jdbc 93feb42; the contained creation is also offered on a VirtualModel node. Checked in the running application.
Left:
- `TestJDBCVirtualModel{OneToMany,ManyToOne,ManyToMany}` were migrated but stay `@Ignore`d (legacy Hbn resource flow).
- No test saves and reloads a VirtualModel created from a template.

### CORE-F-31 — `New > VirtualModel import` on a compilation unit  ·  `DONE`

**GitHub:** [openflexo-team/openflexo-core#155](https://github.com/openflexo-team/openflexo-core/issues/155)

**Problem.** A VirtualModel can only be imported in a compilation unit by typing the `import` in the FML text, or as a
side effect of an edit that references it (`ensureResourceImport`). The browser offers no action to declare one.

**Decision (2026-12-11).** A `New > VirtualModel import` action (`CreateVirtualModelImport`, group of `New > Virtual model`) on an
`FMLCompilationUnit`. Its wizard offers any VirtualModel of the library, top-level or contained (a contained VirtualModel has a
resource of its own: one `import` line in both cases), and an alias, defaulting to the name of the VirtualModel. One row
(2026-12-11): "Declare an alias", a check box (checked by default), then the alias field, greyed out when the box is unchecked;
unchecked, the import is anonymous. When it is checked, the alias is required. Refused: the unit itself, a VirtualModel already imported, an alias that is not an identifier, is an FML
keyword or literal, or is already used by another import or a namespace (including the one the import itself declares). The import
may add a `namespace` line for the resource center of the imported VirtualModel, as `ensureResourceImport` always does.

**Done.**
- Core: `CreateVirtualModelImport` (`fml.action`) over `FMLCompilationUnit.ensureResourceImport`, then sets the alias; no change
  to the metamodel. The FML written is `import VirtualModel Alias from [uri];` or `import [uri];`.
- UI: `CreateVirtualModelImportInitializer` / `CreateVirtualModelImportWizard`, step `DescribeVirtualModelImport.fib`.
- Tests: `TestCreateVirtualModelImport` (flexo-foundation-test: aliased top-level, anonymous contained, alias required unless anonymous, refused cases, save and
  reload), FIB validation in `TestFMLWizardFibs`.

**Resolution (2026-12-11).** Done in openflexo-core and openflexo-ui; checked in the running application. Left, accepted:
- not refused: importing a VirtualModel contained in the importing unit (allowed on purpose), or one that imports the unit back;
- the imported VirtualModel is loaded in the event thread when the wizard ends.

### CORE-F-32 — `New > Element import`: import an element of a resource of any technology  ·  `DONE`

**GitHub:** [openflexo-team/openflexo-core#156](https://github.com/openflexo-team/openflexo-core/issues/156)

**Problem.** An element of a resource (an OWL class, an XSD type...) can only be imported in a compilation unit by typing the
`import` in the FML text, with the import of its resource. The browser offers no action for it, and nothing in the user interface
lets one choose an element of a resource of any technology.

**Decision (2026-12-11).** A `New > Element import` action (`CreateElementImport`, next to `New > VirtualModel import`) on an
`FMLCompilationUnit`. Its wizard chooses the technology, then a type of resource of that technology (its resource factories,
`TechnologyAdapter.getAvailableResourceTypes()`), then a resource of that type (with `FIBResourceSelector`, filtered on the
technology and on the class of the data of that type), then the element, with one of the selectors that the
technology adapter declares for that type of resource (a hook of the technology adapter controller mapping a type of resource to one
or several element selectors, e.g. `FIBOWLIndividualSelector` for the individuals of an ontology). No model slot is handled: the action
declares no `use` (an import does not need one). It declares the import of the resource when the unit has none. Both aliases are
editable: the element's (defaulting to `defaultAbbrevName()`, with the "declare an alias" check box of CORE-F-31) and the resource's
(defaulting to the name of the resource; greyed out, and kept, when the unit already imports the resource under an alias). The objects
of an FML unit are refused (CORE-D-103): a VirtualModel is imported with `New > VirtualModel import`.

**Done.**
- Core: `CreateElementImport` (`fml.action`) over `ensureResourceImport` (then the resource alias) and `ensureElementImport` (then the
  element alias); no change to the metamodel. FML written: `import OWLClass CAT from [ANIMALS:"Cat"];`. Refused: no technology, type
  of resource, resource or element; a resource of another type or technology; the unit itself; an FML object; an element of another
  resource, without identifier, or that its resource does not find again by that identifier (the resolution the import uses when the
  unit is read: an XSD type outside the metamodel's URI space, such as `anyType`); an element already imported; an alias that is not an
  identifier, is a keyword or literal, is already used by an import, a namespace (including the one the import declares) or a use, or
  the same alias for the element and the resource. A refused action changes nothing.
- UI hook (flexo-ui): `TechnologyAdapterController.initializeElementSelectors()` / `registerElementSelector(resourceType, labelKey,
  elementType, componentFile)` / `getElementSelectors(resourceType)`, `ElementSelectorDescriptor`; the `.fib` of a selector has an
  `ElementSelection` (resource data, element) as data.
- Wizard (fml-technologyadapter-ui): `CreateElementImportInitializer` / `CreateElementImportWizard`, step `DescribeElementImport.fib`,
  which shows the selector's `.fib` through `dynamicComponentFile`.
- Selectors declared: OWL classes, properties and individuals (openflexo-owl), XML complex types of an XSD metamodel (openflexo-xml).
  Not declared: the property selector of XML (an import cannot find an XML property again), the cell-range selector of XLSX (a cell
  range has no identifier an import can find again).
- Tests: `TestCreateElementImport` (flexo-foundation-test: choices in order, refused FML object and unit itself, nothing changed),
  `TestCreateOWLElementImport` (owl-ta-test: aliases, refused aliases, anonymous import, save and reload),
  `TestCreateXMLElementImport` (xml-ta-test: import and reload of an XSD type, `anyType` refused), FIB validation in
  `TestFMLWizardFibs`, `TestOWLFibs`, `TestXMLFibs`.

**Resolution (2026-12-11).** Done in openflexo-core, openflexo-ui, openflexo-owl and openflexo-xml; checked in the running
application (an OWL individual imported from SKOS), which showed the import layout defect fixed as P2PP-D-15. Left, accepted:
- an anonymous import of the resource that already exists receives the resource alias (the element import refers to its resource by
  that alias);
- the resource is loaded in the event thread when it is chosen;
- only activated technologies are listed.

### CORE-F-33 — `Instantiate` on a VirtualModel; a VirtualModel instance has a name, no title  ·  `DONE`

**GitHub:** [openflexo-team/openflexo-core#158](https://github.com/openflexo-team/openflexo-core/issues/158)

**Problem.** A VirtualModel is instantiated only from `New > Virtual model instance` on a folder or a container instance, where the
VirtualModel is then chosen again; nothing is offered on the VirtualModel itself. The creation wizard also asks for a title besides the
name, though the name is what identifies the instance: the name of its resource, hence its file name in a file-system resource center.
The title was a persisted attribute of `VirtualModelInstance`, the FML `virtualModelInstanceTitle` was kept `@Deprecated` (CORE-F-8,
phase 5).

**Decision (2026-12-14).**
- The title goes away everywhere: the property `VirtualModelInstance.title` (metamodel and persistence), the action's
  `newVirtualModelInstanceTitle`, the FML `virtualModelInstanceTitle` of `CreationSchemePathElement` and `AbstractAddVirtualModelInstance`
  (no `.fml` used it), the wizards (FML-RT, controlled diagram), the inspector, the REST API. The window title of an instance is its name.
- An `Instantiate` entry (key `instantiate`, default group of the contextual menu) on a top-level, non-abstract VirtualModel and on its
  `FMLCompilationUnit`; neither on an abstract nor on a contained VirtualModel (its instances live in an instance of its container).
  The VirtualModel is preset; the folder of the new instance is chosen in the wizard, by default the root folder of the instances of the
  resource center of the VirtualModel.

**Done.**
- Core: `CreateBasicVirtualModelInstance` gets a second factory, `instantiateActionType`, over the same action and wizard;
  `CreateFMLRTVirtualModelInstance` gets `getInvalidityReason()` (a localization key; `isValid()` and `doAction` rely on it), a settable
  folder (`setFolder`, `isFolderToBeChosen()`), and loses the title (the name is no longer derived from a title).
- Refused by every caller now, `doAction` included (before, only the wizard checked, and the rest ended in an exception or a clash): no
  VirtualModel, an abstract VirtualModel, no folder, a folder in a jar
  resource center (no default folder is proposed there), an empty name, a name already used in the folder or the container.
- The entry's visibility reads the container on the resource, so a right-click loads nothing.
- Labels (user's decision, 2026-12-14): `New > Virtual model instance` becomes `New > Instantiate virtual model`, the wizard is titled
  "Instantiate virtual model" (key `instantiate_virtual_model`), and the name field is labelled "Resource name".
- A contained VirtualModel can still be instantiated in a folder (city-mapping's scripts do it): only the `Instantiate` entry is hidden
  on it.
- An instance saved before still carries `title="..."`: PAMELA's permissive deserialization ignores it, and the next save drops it.
- UI: the step `ChooseVirtualModel.fib` loses the title row and gains a folder row (`FIBRepositoryFolderSelector`), shown only for
  `Instantiate`; the step's checks are those of the action. `CreateBasicVirtualModelInstanceInitializer` serves both factories.
- Tests: `TestInstantiateVirtualModelAction` (flexo-foundation-test: visibility, preset VirtualModel and default folder, refused cases,
  creation, duplicate name, loading of a legacy `title` attribute).

**Resolution (2026-12-14).** Done in openflexo-core (48e3fac1f), openflexo-ui (bea6f80), openflexo-diagram (dff2c63),
openflexo-server (19fffcb) and the callers of 12 other repositories; checked in the running application. Left, accepted:
- a contained VirtualModel can still be instantiated directly in a folder (FML scripts do it); only the `Instantiate` entry is hidden;
- the description typed in the FME PowerPoint free model wizard, formerly stored as the title, is no longer kept;
- the FME sample-data wizards keep their own label for the name of the instance.

### CORE-F-43 — Replace the dialogs generated from the widget annotations of behaviour arguments  ·  `TODO`

**GitHub:** [openflexo-team/openflexo-core#176](https://github.com/openflexo-team/openflexo-core/issues/176)

**Problem.** The annotations that choose the widgets of the arguments of a behaviour (`@UI(@TextField(value = "title", label = "book_title"))`,
`FlexoBehaviourArgument.WidgetType`) are deprecated (decided with the user, 2026-12-22), but the platform still runs on them:
`ParametersRetriever` of `flexo-ui` builds the dialog that asks for the arguments from them (`TechnologyAdapterController.makeWidget`), in the
wizards that run a behaviour, create a concept instance or create a model instance (`FIBParametersRetrieverWidget`), and in the initializers of
the navigation and synchronization schemes. The spec still presents them as current (§11.5). The completion of FML no longer proposes them
(`CORE-F-42`).

**Verified (reading the code, 2026-12-22).** `FlexoBehaviourArgument.getWidgetType` compares the annotation name with the case taken into
account: the model reads `Checkbox`, while FML files of the repositories write `@CheckBox` (`DiagramSpecification.fml` of the integration
tests, `UIAnnotations.fml`), so their widget is very likely ignored (not reproduced on screen). `CHECKBOX_LIST` reads `Checkboxist`.

**Goal (not decided).** A way to define the dialog of a behaviour that replaces the generated one, or the generated dialog without widget
annotations (a widget chosen from the type of the argument only), then the removal of `WidgetType`, of the annotations and of their readers.

**Open questions.** What replaces the generated dialog (a `.fib` of the container, named by convention or by an annotation on the behaviour,
as for concepts); what becomes of the labels (`label = "key"`, localized dictionary); what happens to the existing FML that uses the annotations
(migration, or ignored); the parameters of technology adapter types that rely on a specialised `makeWidget`.

**Related.** `CORE-F-42` (completion); `CORE-F-4` (components of the container); the spec, chapter 11.

**Acceptance criteria.** To be written once the replacement is chosen with the user. The spec no longer presents the annotations as current.

## Technical debt

### CORE-F-8 — Remove the XML serialization of VirtualModels and the deprecated FML API  ·  `DONE`

**GitHub:** [openflexo-team/openflexo-core#124](https://github.com/openflexo-team/openflexo-core/issues/124)

**Problem.** 3.0 no longer supports the `.fml.xml` serialization of VirtualModels, but flexo-foundation still carries it:
the XML load/save path of `CompilationUnitResourceImpl` (`PersistencyStrategy`, default `XML2FML`), `XMLToFMLConverter`,
the edition actions only the XML could produce (`AddFlexoConceptInstance`, `AddToListAction`, `IncrementalIterationAction`…),
the `_get/_set` accessors holding cross-references as URI strings (`_getFlexoConceptTypeURI`, `_getParentFlexoConceptsList`…,
also in flexo-ontology), about 120 other `@Deprecated` members, `@FMLMigration`, and the `@XMLElement`/`@XMLAttribute`
annotations of the definition classes (in core and in every technology adapter). `fml/rt` keeps its XML: `.fml.rt` instances
are still serialized that way.

**Phases.** 1. test fixtures and migration tests; 2. cut the XML path; 3. remove the XML-only edition actions and their UI;
4. remove the URI-string accessors; 5. other `@Deprecated`, family by family (renames last); 6. remove the XML annotations of
the definition classes; 7. remove `@FMLMigration`. Each phase compiles in the openflexo-dev composite and keeps the tests green.

**Phase 1 (2026-11-08).** No `.fml.xml` fixture was worth migrating. Deleted: the migration tests (`TestFMLMigration` in core
and diagram-ta, `TestMigrateEditionActions`, fixture `MigrationVM`), the `*XMLVersion` tests and fixture of diagram-ta, the
duplicates `TestControlledDiagramViewPoint2` and `TestViewPointA` (with `TestFMLEditorWithDiagramTA` and the two "FromJar"
steps of `TestDiagramFeaturesBindingModelManagement`: their jar dependency is commented out), and the docx fixtures
`TestLibraryViewPoint`/`TestLibraryViewPoint2`, which no longer loaded at all. Tests repointed to the textual models
`TestControlledDiagramViewPoint` and docx `FML/TestLibrary.fml` (that one revealed DOCX-D-2).

**`FMLClassDiagram` migrated (2026-11-08).** The model of fml-diagramming-extension (used by the Modeller) is textual FML; the
XML version loaded but carried 19 validation errors, so the feature could not work. Now proven by
`TestFMLClassDiagramVirtualModel` (load, 0 validation error, instantiation, representation of a concept and its properties,
creation of a concept from the palette). It needed CORE-D-41 and CORE-D-42; the role `concept` is now `flexoConcept`.

**Last `.fml.xml` removed (2026-11-08).** Deleted with their unparseable 2022 pretty-print, none being used by a test:
xlsx-ta-test-rc `RootVM`/`PersonListing`, the copy of `TestXXVM` in capella-ta-test-rc, `XXX`/`TestVM` of the unbuilt
`xxxmodule` (its `.fib` and `XXXCst` still name `http://openflexo.org/xxxmodule/XXX.fml`, to rewrite if the module is revived).
`TestXXVM` of the TA template xx-ta-test-rc is rewritten in textual FML and run by `AutomatedTests/TestXXVM.fmlscript`.
No `.fml.xml` is left in the workspace: phase 2 can start.

**Phase 2 (2026-11-08).** The XML path is cut: `CompilationUnitResourceImpl` reads and writes textual FML only
(`PersistencyStrategy`, the XML load/save, the metadata read from the XML root, `doesIODelegateExist` special case removed),
`XMLToFMLConverter`, `FML_XML_SUFFIX` and `FMLObjectImpl.IS_CONVERTING_FROM_XML` are deleted. A `Xxx.fml/` directory holding only a
`Xxx.fml.xml` gives no resource, and `CompilationUnitResourceFactory.isIncompleteArtefact` logs a warning naming it (not covered by a
test: no such fixture is left).

**Phase 3 (2026-11-08).** The edition actions only the XML could produce are deleted, with their factory methods, `@Import`s,
editor entries, icons, inspectors, documentation pages and validation key: `AddFlexoConceptInstance`, `AddVirtualModelInstance`,
`CreateTopLevelVirtualModelInstance`, `AbstractAddFMLRTVirtualModelInstance`, `ExecuteFML`, `FireEventAction`, `AddClassInstance`,
`AddToListAction`, `RemoveFromListAction`, `IncrementalIterationAction` (the textual equivalents are `new X(...)`, `fire`,
`list.add(x)` / `list.remove(x)` and `for (int i = ...; ...; ...)`). Decided with the user: the editor's "add to list" (creation
wizard and `AddToAction`) is kept and now writes `list.add(value)` (`AssignableAction.addToList`: an expression is rewritten in
place, any other action is first declared as a variable `valueToAdd`), proven by `TestControlGraph.testAddToList`; the REST routes
`add-to-list` / `remove-from-list` of http-server are removed (their tests were already commented out). The two diagram-ta
strategies mapping a shape or connector to a concept instance now write `<vmi>.new Concept()`. The fml-parser nodes still named
`AddFlexoConceptInstanceNode`, `AddVirtualModelInstanceNode`, `AddClassInstanceNode` build `CreationSchemePathElement`s: a rename
left for phase 5.

**Phase 4 (2026-11-09), core only.** The `_get/_set` URI-string accessors of flexo-foundation are removed. Decided with the user: a
reference the textual FML carries becomes a typed PAMELA property, and flexo-ontology / owl-ta keep theirs for now (there the string is
the storage, and `ClassRole.conceptURI` / `AbstractSelectIndividual.ontologyClassURI` are FML syntax).
- Measured first: when the FML editor merges the text it has just parsed (`updateWith()`), the strings did not carry the references;
  most of them were already lost or pointed into the parsed compilation unit (CORE-D-43). `TestUpdateWithReferences` now pins every one.
- A concept is carried by a `FlexoConceptInstanceType` property whose `@Updater` translates it into the current typing space: the type
  of a role (already so), of the `select`s (`fetchedType`, now also routed for `select` of VirtualModel instances), of `begin match` /
  `match` / `end match` (`matchedType`, now a PAMELA property), of a listener (`eventType`), the parents of a concept
  (`parentFlexoConceptTypes`; `parentFlexoConcepts` is now derived for the merge), and the instantiated type of `NewFlexoConceptInstance`
  and the parent of `CreateFlexoConcept`.
- A behaviour, a parameter or a property is carried by `FMLNamedReference` (new): an immutable reference by name, compared by name,
  resolved by its holder in its own context (the matched concept, the called behaviour), the `@Updater` keeping the name only. Used for
  the criteria of a `match`, the behaviour and the arguments of an `end match`, the creation scheme of `NewFlexoConceptInstance`, the
  deletion scheme of `DeleteFlexoConceptInstance`, and the parameter of the four argument classes.
- Left out: the deprecated creation scheme of `FlexoConceptInstanceRole` is a plain field (no FML syntax, for phase 5); the URI property
  of jdbc-ta `AbstractPerformSQLQuery` and those of flexo-ontology / owl-ta (to do with the ontology rework); the behaviour of
  `end match ... unmatched: someMethod(...)` is parsed since CORE-D-2 was fixed (2026-11-12): the test no longer sets it.
- For phase 6: PAMELA calls a property "serializable" only when it carries `@XMLAttribute`/`@XMLElement`
  (`ModelProperty.isSerializable()`), and that decides the list matching of `updateWith()` (`CompareAndMergeUtils.getDistance`) and
  the "modified" marking. The XML annotations cannot be removed before this definition changes.

**Phase 5 (2026-11-09), other `@Deprecated`.** Checked caller by caller across the workspace first: most of the deprecated API is
in fact alive. Decided with the user: remove the dead ones, the old GUI hints of a behaviour, the use declarations of `VirtualModel` and
the old inspector model; list the alive ones (below) for a decision item by item; renames last.
- Dead, removed: `RolePropertyValue`, the `CreateActionScheme` entity of `fml/ta` (never declared), `SynchronizationScheme`'s
  `synchronizedVirtualModel`, `NotifyPropertyChangedAction.staticPropertyName`, `ModelSlot.getFMLRepresentationForConformToStatement`,
  commented-out leftovers of fml-parser.
- GUI hints with no FML syntax (only the XML carried them), removed: `FlexoBehaviour.longRunningAction` / `stepsNumber` (and
  `LongRunningActionSchemeAction`), `definePopupDefaultSize` / `width` / `height`, `AbstractActionScheme.conditional` (superseded by
  `@Enable`), with their widgets and dictionary keys. A long-running action scheme, if wanted again, is an annotation to design (UI-F-2).
- `VirtualModel.getUseDeclarations` / `getAccessibleUseDeclarations` / `uses` / `declareUse` and the adder/remover removed: the use
  declarations live in `FMLCompilationUnit`; the three internal callers moved there.
- The old inspector model removed: `FlexoConceptInspector`, `InspectorEntry`, their binding models, `FlexoConcept.getInspector` /
  `getOrCreateInspector` / `getApplicableInspector`, the `CreateInspectorEntry` action and wizard, the "Define inspector" step of the
  concept-creation wizards (`defineInspector`, `performCreateInspectors`), the legacy tab of `ModuleInspectorController` (a concept
  without a container `.inspector` now shows the basic inspector only), the inspector nodes of the FML browsers. The entries that
  concept creation used to generate (core, diagram-ta, jdbc-ta, gina-ta) were never saved; creating an inspector at creation time
  again is CORE-F-9. fml-gina-extension's widget scaffolding is a detached `FlexoBehaviourParameter` instead of an `InspectorEntry`.
- Alive, kept `@Deprecated` until decided (callers outside the declaring file, measured 2026-11-09):

| API | Users | What it is |
|---|---|---|
| `FlexoObject.addActionForClass` / `removeActionFromClass` | ~150 files, every repository | the registration of FlexoActions on a class |
| `TechnologySpecificActionDefiningReceiver` (receiver) | ~90 files, every TA | the receiver of TA edition actions (`in (x)`) |
| `FlexoConceptInstance.getModelSlotInstance(...)` | ~60 files | access to the model slot instances of an instance |
| `AbstractCreateResource.relativePath` | ~50 files | static relative path of a created resource (`dynamicRelativePath` exists) |
| ~~`CreationSchemePathElement.virtualModelInstanceTitle`~~ | removed (CORE-F-33) | title of a created VirtualModel instance |
| `VirtualModel` / `FMLCompilationUnit.getVirtualModelNamed`, `FMLCompilationUnit.getFlexoConcept(String)`, `getObject` | ~45 files | lookup by name or URI |
| `VirtualModel.getCompilationUnitResource` | ~70 files | the resource of a VirtualModel |
| `FlexoConcept.getFlexoBehaviour(String)` | ~40 files | behaviour lookup by name |
| `SynchronizationScheme` (the class) | ~30 files | the `synchronize` behaviour of a VirtualModel |
| `ExecuteFlexoBehaviour`, `DeleteFlexoConceptInstance` (the classes) | FML syntax | `FMLRT::ExecuteFlexoBehaviour(...)`, `delete` |
| `VirtualModel.modelSlotNatureClass` | jdbc-ta | gives `CreateJDBCVirtualModel` an `HbnVirtualModelInstanceType`; not in FML text, lost on reload |
| `FlexoConceptInstanceRole.creationScheme` | core | plain field since phase 4, fallback of `NewFlexoConceptInstance` |
| 8 binding classes (`FlexoBehaviourParameter*PathElement`, `*ParameterBindingModel`, `FlexoConceptInstancePathElement`), `FMLBindingFactory` constants | core | the implementation of `parameters.x`, `parametersDefinitions`, `flexoConceptInstance` |
| `KVCFlexoObject`, `DefaultFlexoObject` | `FlexoObservable`, `RepositoryFolder`, `VirtualModelLibrary`, ontology, pdf-ta | base classes, to become PAMELA |
| `DirectoryContainerResource.get/setDirectory`, `ModelSlot.makeFlexoRole` / `getModelSlotName`, `CompilationUnitResource.setUsedModelSlots` | 5-10 files each | resource and model slot plumbing |
| fml-parser `getCompilationUnitAnalyzer` | 79 uses | the analyzer of the unit being parsed |
| flexo-ontology `isNamedClass` / `isRootConcept`, `AddIndividual` URI | ontology TAs | with the ontology rework |

**Phase 5 renames (2026-11-09).** The renames the `@FMLMigration` markers asked for, markers removed:
`FlexoBehaviourParameter` → `FlexoBehaviourArgument` (core, ui, and every TA using it; its inspector is now
`Inspectors/FML/FlexoBehaviourArgument/`), `JavaRole` → `FMLVariable` (its `@FML` keyword too; nothing in a `.fml` names it, a variable
is written `Type name;`), `JavaActorReference` → `FMLVariableActorReference` (still `.fml.rt` XML: `JavaActorReference` is kept as a
deprecated XML tag so older instances load), and the fml-parser nodes `Add{FlexoConcept,VirtualModel,Class}InstanceNode` →
`New…InstanceNode`. Kept as they are: the names derived from the parameters collection (`FlexoBehaviourParametersType`,
`FlexoBehaviourParameter*PathElement`, `ConfigureFlexoBehaviourParameters`, `createFlexoBehaviourParameter`…), the XML tag
`GenericBehaviourParameter`, and `FMLDataBindingRole`'s `@FML("JavaRole")`.

**Phase 6, measured before deciding (2026-11-09).** Candidate rule for FML definitions: a property counts for "modified" and for the
matching of `updateWith()` when it is neither derived nor inverse nor marked transient, instead of when it carries an XML annotation.
Measured with the rule behind a flag (temporary code, removed): 2590 definition properties are XML-marked, 964 others are neither
derived nor XML-marked. Over the 16 usual suites only one test changes: `TestBehaviourAvailability.test5` — `FMLObject.metaData` (the
annotations) now weighs in the matching, a reorder is attempted and PAMELA fails because the property has no `@Reindexer`. 48 properties
are set at least once under the rule; sorted:
- transient (print / parse helpers, caches): `prettyPrintDelegate` (128 entities), `FMLPropertyValues`, the `object` / `property` /
  `value` / `instances` / `enum` of the `FMLPropertyValue`s, `unresolvedPropertyName`, `flexoResource`, `accessedVirtualModel`,
  `roleName` (an alias of `name`), `serializationRepresentation` (to check);
- parent pointers without a declared inverse (to exclude like inverses): the `owner` of meta-data and of call arguments;
- data, so far ignored by "modified" and by the matching: `type`, `modelSlot`, `key`, `valueExpression`, `matchedType`,
  `fetchedType`, `metamodelElement`, `label`, `targetType`, `fromType` / `toType`, `eventType`, the typed references of phase 4
  (`behaviourReference`, `propertyReference`, `paramReference`, `creationSchemeReference`), `parentFlexoConceptTypes`, and the values
  of TA annotations set through `FMLModelContext$FMLProperty.set` (`ontologyClass`, `objectProperty`, `call`, `transparency`, …).
On loading, the rule marks nothing modified (the load resets the status); printing marks 2 more resources of 22 because of the
`FMLPropertyValue` helpers. Validation and printing already mark resources modified without the rule (CORE-D-45).

**The same rule on every PAMELA model, measured (2026-11-10).** Proposed by the user: persistent = not derived and not `@Transient`
for all PAMELA models, the XML annotations keeping only the mapping role. ("Not inverse" is not needed: PAMELA already makes the single
side of an inverse pair derived.) 28 suites (pamela, pamela-editor, gina, diana non-UI, core, ui, 7 TAs, formod, FME), all green
without the rule. With it: pamela, pamela-editor, gina, diana, pptx, owl, formod, FME, fml-parser, fml-cli, ui, http-server unchanged;
red: docx 25, xlsx 17, jdbc 12, flexo-foundation-test 5, xml 2. Cause verified for xlsx and jdbc: models built by a converter from a
native file (POI rows and cells, JDBC lines) are not deserialized by PAMELA, so every setter called while building them now marks them
modified, and `setIsModified` climbs `getResourceData()` through a parent not set yet (`ExcelCell.getExcelSheet()`,
`JDBCLine.getResultSet()`) -> NPE. In core: reading a localized dictionary marks it modified; `TestPopulateVirtualModelInstance` not
analyzed; docx and xml not root-caused. Census over the 933 entities loaded: 7765 XML-mapped properties, 609 derived, about 3100 neither
(core 950, gina 243, diana 60, pamela 47, TAs 1800). The properties set under the rule are mostly runtime links: the
`serviceManager` / `factory` / `resourceCenter` / `technologyAdapter` of every resource, the `flexo_resource` of IO delegates, the
native handles of TA models (`ExcelRow.row`, `ExcelCell.cell`), GINA's `controllerClass` / `customTypeManager` / `fibLibrary` /
`parent`, DIANA's mouse controls. Note: an `@XMLElement` on an entity does not mean it is saved in XML (many TA model entities carry one
and are rebuilt from their native file).

**Phase 6, batch 1 (2026-11-10): flexo-foundation.** Persistence no longer depends on the XML annotations (PAMELA-F-3, the rule is
the only one), so they are removed from the FML definitions. Which classes are definitions was decided by a probe, not by package:
the FML-RT meta-model contains nearly every definition (PAMELA follows `getFlexoConcept()` and the other references), so the criterion
is "reachable from the runtime roots (the VirtualModelInstance and the actor references of every model slot) through XML-mapped
properties only". In flexo-foundation that gives 98 definition interfaces (243 annotations removed) and leaves only `FlexoObject`
shared with the `.fml.rt`; the actor references and model-slot instances keep their mapping, wherever their package. PAMELA now only
requires distinct XML tags between XML-mapped entities (the tag of an unmapped one falls back on its simple name and may clash).
`FMLObject.getStringRepresentation()` defaults to "interface name + name" instead of an XML dump; the debug prints of
`DuplicateVirtualModel` and the XML dumps of definitions in the tests are gone (the tests print the FML instead). Batch 2: the
technology adapters, formod, flexo-ontology and flexo-documentation (their probe runs where their adapter is loaded).

**Phase 6, batch 2 (2026-11-10): the technology adapters.** The same probe, run in the test module of each of the 23 adapters with
every adapter on its classpath activated, roots extended to every instance, actor reference and model-slot instance type (the
reflected VirtualModelInstances of xlsx, xml and rest included): 272 definition files (model slots, roles, edition actions, fetch
requests, URI processors), plus 21 definition classes no meta-model reaches (dead roles and actions); 540 annotations removed, in
flexo-ontology, flexo-documentation, formod's b-ta and 21 adapter repositories. Kept: every actor reference, model-slot instance and
reflected instance, and the adapters' own models (none of them points to a definition through an XML-mapped property).

**Phase 7 (2026-11-11): `@FMLMigration` removed.** 31 markers were left, all on members kept for the XML format. Decided with the
user: remove the members, not only the marker.
- diagram-ta: `DropScheme`, `LinkScheme` and `DrawRectangleScheme` stored their targets twice, as the typed types the FML attributes
  show (`targetType`, `fromType` / `toType`, `childrenType`) and as URI strings (`target`, `fromTarget` / `toTarget`, `children`). The
  strings and their `_get/_set` accessors are gone; `getXxxTargetFlexoConcept()` / `getChildrenFlexoConcept()` are now plain
  conveniences derived from the type (no longer deprecated), their setters set the type, and changing the type fires the concept event the
  binding models listen to. `DrawRectangleScheme.isTopTarget()` read the string, so a scheme declaring a `targetType` still counted as
  drawing at top level: it is now "no target type". Unchecking "top level" in its inspector starts from the concept declaring the scheme.
  FME built behaviour bodies with the removed property names as variable names: it now uses the binding-model constants
  (`DropSchemeBindingModel.TARGET`, `LinkSchemeBindingModel.FROM_TARGET` / `TO_TARGET`).
- diagram-ta `ShapeRole.parentShapeRole` is not a leftover but the API the wizard and inspectors use over `containerElement`: kept,
  markers and `@Deprecated` removed, and it is no longer a PAMELA property (it was persistent under PAMELA-F-3, duplicating
  `containerElement`).
- flexo-ontology `AddIndividual._getOntologyClassURI` removed (the class is the typed `ontologyClass`, else the role's type).
- `FMLMigration` itself is deleted.

**Done (2026-11-11).** Checked against the criteria below: no `.fml.xml` left in the workspace, `XMLToFMLConverter`,
`PersistencyStrategy`, `FML_XML_SUFFIX` and `FMLMigration` gone; the touched modules compile with javac and with ECJ (pamela-core,
flexo-foundation, flexo-ontology, diagram-ta, diagram-ta-ui, fme-diagram: no error); the 28 usual suites and the 15 other adapter test
modules give the results they gave before (CAPELLA-D-1 apart). Still open beside it: CORE-D-45.

**Acceptance criteria.** No `.fml.xml` read or written by the platform; `XMLToFMLConverter`, `PersistencyStrategy`,
`FMLMigration` gone; core and touched repositories compile (javac and ECJ) with unchanged test results.

### CORE-F-9 — Create the inspector of a concept when creating the concept  ·  `TODO`

**GitHub:** [openflexo-team/openflexo-core#125](https://github.com/openflexo-team/openflexo-core/issues/125)

**Problem.** The concept-creation wizards had a "Define inspector" step that built a `FlexoConceptInspector` with an entry per chosen
property. That model had no FML syntax, so the inspector was lost at the first save, and it was removed with it (CORE-F-8 phase 5). The
inspector of a concept is now a `Xxx.inspector` GINA component in the `Xxx.fml/` container, written by fml-gina-extension's
`CreateInspector`, which core and fml-technologyadapter-ui cannot call (it depends on them).

**Options.** A post-creation hook that a UI module contributes (fml-gina-extension runs `CreateInspector` with the chosen properties);
or the wizard step moves to fml-gina-extension.

**Acceptance criteria.** Creating a concept (core, diagram-ta, jdbc-ta, gina-ta wizards) can produce its container `.inspector`, saved
with the model and shown in the running application.

### CORE-F-16 — `FlexoBehaviourAction` should not implement `RunTimeEvaluationContext`  ·  `TODO`

**GitHub:** [openflexo-team/openflexo-core#4](https://github.com/openflexo-team/openflexo-core/issues/4)

**Problem.** Analysed as a design issue (for example for the management of the DropScheme in the Diagram technology adapter).
`FlexoBehaviourAction` still declares `implements RunTimeEvaluationContext` (checked 2026-11-17, branch 3.0).

**Notes.** Since `CORE-F-11` the execution contexts are `STRICT` (`FlexoBehaviourAction`, `LocalRunTimeEvaluationContext`, the interpreter of fml-cli), which
is a dependency to take into account.

**Original report** by `sylvain-openflexo`, 2022-12-09 (issue openflexo-core#4):

> This has been analyzed as a design issue (for example for DropScheme management in Diagram TA) and should be refactored.

### CORE-F-19 — A single container/contents association for FlexoConcepts  ·  `DONE`

**GitHub:** [openflexo-team/openflexo-core#132](https://github.com/openflexo-team/openflexo-core/issues/132)

**Problem.** A nested FlexoConcept is held by two PAMELA compositions, both `@Embedded` and `@CloningStrategy(CLONE)`:

- `VirtualModel.flexoConcepts` ↔ `FlexoConcept.owner`: a flat list of all the concepts of a compilation unit, nested ones included.
  The parser fills it after the fact (`VirtualModelNode.bindEmbeddedFlexoConcepts`, itself marked deprecated), and
  `CreateFlexoConcept` adds every new concept to it.
- `FlexoConcept.embeddedFlexoConcepts` ↔ `FlexoConcept.containerFlexoConcept`: the nesting.

As a result:
- The PAMELA closure, cloning, deletion and notifications are doubled.
- Every adder and remover fires hand-written notifications for both sides (`allRootFlexoConcepts`, `InnerConceptsFacet`).
- `getAllRootFlexoConcepts()` and the pretty-print (`getAllEmbeddedFlexoConceptsDeclaringThisConceptAsContainer`) have to filter
  the flat list.
- The `inside X` clause (`AbstractFlexoConceptNode.finalizeDeserialization`) can set a container in another compilation unit
  (`hasExternalContainer`, `requiresExternalContainerDeclaration`), which makes the composition cross resources. No `.fml` of the
  workspace uses `inside`.

**Target (decided 2026-11-18).**
- One association, `FlexoConcept.container` ↔ `contents`. It is the only composition, and it is lexical: the container of a nested
  concept is its enclosing concept, and the container of a root concept is its VirtualModel.
- `getOwningVirtualModel()` / `getOwner()` climb the containers.
- `VirtualModel.getAllFlexoConcepts()` is derived (the whole tree) and notified. Each `getFlexoConcepts()` call site (~142, ~25
  repositories) is reviewed and moved to the direct contents or to all concepts.
- `getApplicableContainerFlexoConcept()` (the container inherited from parents) stays a derived computation, not a stored link
  (revised in step 4b: removed, the container is never inherited).
- The `inside` clause leaves the grammar.

**Not covered.** VirtualModel-in-VirtualModel containment stays resource-based (`getContainerVirtualModel`): a VirtualModel's
`container` is null. The same dual structure in the runtime model (`owningVirtualModelInstance` / `containerFlexoConceptInstance`)
is a possible follow-up.

**Plan.** The steps are phased, and each is reviewed before the next.
1. Characterisation tests first. They pin URIs and local URIs of nested concepts, root concepts, the owning VirtualModel, the
   pretty-print round trip, cloning, deletion of a container concept, the notifications on add and remove, and the FML editor
   browser.
2. Single storage. The old accessors (`getOwner`, `getContainerFlexoConcept`, `getEmbeddedFlexoConcepts`,
   `VirtualModel.getFlexoConcepts`...) become `@Deprecated` aliases that delegate. Remove `bindEmbeddedFlexoConcepts` and the
   doubled notifications.
3. Migrate callers repository by repository (openflexo-dev composite): Java first, then the `.fib` / `.inspector` bindings
   (`flexoConcepts`, `embeddedFlexoConcepts`, `containerFlexoConcept`, `owner`).
4. Remove `inside` from `fml.sablecc` and from the concept nodes, with `hasExternalContainer()`,
   `requiresExternalContainerDeclaration()` and the `hasExternalContainer` branch of `getAllRootFlexoConcepts()`.
   4b. Then the inherited container: a concept extending a nested one is declared in the container of its parent (`CORE-D-95`), so
   `getApplicableContainerFlexoConcept()` and `setApplicableContainerFlexoConcept()` only serve invalid models; the runtime that
   resolves the container of an instance (`FMLContainerResolver`, `AbstractAddFlexoConceptInstance`, `ContainerPathElement`) then
   reads the direct container. Only once `CORE-D-96` is fixed: until the validation reports every such model, a model it misses
   (a concept extending a root concept that extends a nested one) would change behaviour at run time without any message.
   `CORE-D-96` is fixed (2026-11-21): every ancestor is checked, so 4b is no longer blocked.
5. Remove the aliases.

**Acceptance.**
- A nested concept has exactly one composite parent.
- The tests of openflexo-core, openflexo-ui, the technology adapters, formod, FME, the modelers and the integration tests are as
  green as before.
- The pretty-print round trip of the FML corpus is unchanged.
- In the application, opening, editing (create, delete a nested concept), saving and reloading a VirtualModel with nested concepts
  behaves as before.

**Progress (2026-11-19).**
- Phase 1 done: `TestConceptContainment` (fml-parser) pins containers, inherited containers, URIs, lookup, round trip, add, move,
  delete, clone and notifications; `KnownDefectsConceptContainmentTest` reproduces `CORE-D-86`, expected to be fixed by phase 3. `CORE-D-91`
  (printing by the inherited container) was fixed on top of phase 2, with the containment rule of `CORE-D-95`.
- Phase 2 done: `container` ↔ `contents` is the only stored containment; `owner`, `containerFlexoConcept`, `embeddedFlexoConcepts` and
  `VirtualModel.flexoConcepts` are deprecated derived methods, still notified under their names; `VirtualModel.getAllFlexoConcepts()`
  is derived (a new list at each call); `bindEmbeddedFlexoConcepts` is gone; `inside X` with `X` in another unit is a parse issue; the
  paste handlers paste into `contents`. Only the outermost `setContainer` notifies: the re-entrant call PAMELA makes through the inverse
  property announced a null owner, which emptied the binding model of a concept moved inside its VirtualModel (found by the review).
- Semantics of the deprecated aliases, to keep in mind while migrating the callers: `removeFromFlexoConcepts` takes the concept out of
  its container at any depth; `addToFlexoConcepts` does nothing for a concept already declared in the VirtualModel; `moveFlexoConceptToIndex`
  only reorders root concepts; `getFlexoConcepts()` lists the root concepts first, then the nested ones depth first (for concepts created
  by actions, the order is no longer the order of creation); `owner` is notified for the whole subtree of a concept moved to another
  VirtualModel.
- For phase 3 (found in the application, 2026-11-19): the "container" field of `FlexoConcept.inspector` is bound to the deprecated
  `containerFlexoConcept`, so it shows nothing for a root concept. Bind it to `container`; the selector (`FlexoConceptSelector.fib`)
  must offer the VirtualModel itself (back to the root) and list nested concepts (its tree follows `childFlexoConcepts`, the
  inheritance, not `contents`).
- Checked in the Maintainer (2026-11-19): moving a root concept into another one with the inspector moves it with its nested concepts.
- Found in the Maintainer, not caused by CORE-F-19 (same result without it): copying a concept with a `void` behaviour fails
  (`PAMELA-D-7`); undoing the deletion of a concept leaves it deleted and its lists reversed (`PAMELA-D-8`). Not checked: dragging a
  concept in the bottom-left browser (embedding mode) does not even start; whether it worked before is not known.
- Checked in the Maintainer (2026-11-20), once `CORE-D-92`, `CORE-D-93`, `PAMELA-D-7` and `PAMELA-D-8` were fixed: re-parse, creation
  in a container, move with the inspector, copy and paste, deletion then undo, close and reopen, save and reload (`CORE-D-94` not seen
  again), and the containment rule of `CORE-D-95` (validation error). Found: the inner-concepts facet was created inside an undo by
  the notification of a contents change (fixed: only an existing facet is notified); `CORE-D-97` (printed text after the last root
  concept leaves the VirtualModel). Not checked: drag and drop in the browser, which does not start.
- Phase 3a done (2026-11-20), openflexo-core. Decided with the user: `getContainerFlexoConcept()` (the enclosing concept, null for a
  root concept and for a VirtualModel) and its inverse `getEmbeddedFlexoConcepts()` / `getEmbeddedFlexoConcept(String)` (empty for a
  VirtualModel) stay, as non-deprecated derived reads. Still deprecated, for phase 5: the writes (`setContainerFlexoConcept`,
  `add/removeFromEmbeddedFlexoConcepts`, `setEmbeddedFlexoConcepts`, `moveEmbeddedFlexoConceptToIndex`) and the whole
  `VirtualModel.flexoConcepts` family. Convention for the callers: `getFlexoConcepts()` becomes `getAllFlexoConcepts()`, or
  `getContents()` where the code wants the direct children; a creation adds to its container (`addToContents`), a move sets the
  container (`setContainer`). The parser attaches every nested declaration through one `attachToEnclosingConcept()`, which fixed
  `CORE-D-86`. `TestConceptContainment` keeps the deprecated sequences on purpose until phase 5.
- Phase 3b done (2026-11-20), openflexo-ui: no deprecated containment call or binding left; drag and drop moves through `setContainer`
  under one rule (`FMLFIBController.isAcceptableContainer`: its own VirtualModel or one of its concepts, never the concept itself nor
  one nested in it); the FlexoConcept inspector edits `container`; `FIBFlexoConceptSelector` has a container mode (tree on `contents`,
  reset = root concept); the creation wizard chooses the container in the focused VirtualModel. `VirtualModel` fires
  `allFlexoConcepts` for the bindings moved to it. Not checked in the application. Not decided: the selector does not apply the
  containment rule of `CORE-D-95`, so it may offer a move the validation then reports.
- Found by the review of phase 3b: after a move, `removeFromContents` no longer resets the container (a stale `scheduledSets` entry of
  PAMELA's `DefaultSinglePropertyImplementation.set` makes the inverse `set(null)` look like a loop); `delete()` of a moved concept is
  affected too. Recorded and fixed as `PAMELA-D-9` (2026-11-22): the deletion was not affected after all; detaching (`removeFromContents`,
  `setContainer(null)`) was.
- Phase 3c done (2026-11-20): openflexo-diagram, free-modelling-editor, openflexo-docx, openflexo-jdbc, openflexo-owl,
  openflexo-server, formod, modelers and openflexo-integration-tests no longer call the deprecated containment API; `.fib` bindings
  on `flexoConcepts` moved to `allFlexoConcepts` or `contents`. Found on the way: `DIAGRAM-D-5` (fixed). Outside openflexo-core, only
  the deprecated aliases themselves are left, for phase 5.
- Phase 4 done (2026-11-21). Decided with the user: the `inside` clause is removed completely (`kw_inside`, `inside_clause`,
  `FMLKeywords.Inside`, the fragments and pretty-print of the concept nodes, the keyword of the FML editor's token maker): `inside` is
  an ordinary identifier again, and containment is declared by nesting only. `hasExternalContainer`,
  `requiresExternalContainerDeclaration` and `getAllEmbeddedFlexoConceptsDeclaringThisConceptAsContainer` are gone;
  `getAllRootFlexoConcepts` lists the contents of the VirtualModel whose container is not inherited: a root concept whose container
  is inherited, from its unit or another one, is shown nowhere and cannot be instantiated at the root (decided: kept hidden; `CORE-D-95`
  reports it, except in the cases of `CORE-D-96`). Specification updated (chapters 2, 5, 13, appendix A) and website pages regenerated.
  Step 4b (the inherited container) is deferred until `CORE-D-96` is fixed (decided with the user).
- Step 4b done (2026-11-22). `getApplicableContainerFlexoConcept()`, `setApplicableContainerFlexoConcept()` and the
  `applicableContainerFlexoConcept` notification are removed (decided with the user: no deprecated alias). The runtime resolvers
  (`FMLContainerResolver`, `AbstractAddFlexoConceptInstance`, `NewFlexoConceptInstance`, `MatchFlexoConceptInstance`, the factory of
  instances), `ContainerPathElement`, `CreationSchemePathElement`, `FlexoConceptBindingModel` (the type of `container`) and the
  instance selector of openflexo-ui read the declared container. Decided with the user: a concept of an invalid model (declared at
  the root, extending a nested concept) is a root concept as declared, listed by `getAllRootFlexoConcepts` and instantiable in the
  VirtualModel instance; the validation error (`CORE-D-95`) is the only report. Specification §5.2.1 and chapter 14 updated.
- Phase 5 done (2026-11-22): the deprecated aliases are removed: `VirtualModel.getFlexoConcepts`, `setFlexoConcepts`,
  `addToFlexoConcepts`, `removeFromFlexoConcepts`, `moveFlexoConceptToIndex` and the `flexoConcepts` notification (`FLEXO_CONCEPTS_KEY`);
  `FlexoConcept.setOwner`, `setContainerFlexoConcept`, `setEmbeddedFlexoConcepts`, `add/removeFromEmbeddedFlexoConcepts`,
  `moveEmbeddedFlexoConceptToIndex`. No caller was left in the main sources of the workspace (only commented-out code, and methods
  of the same name on other types: `VirtualModelInfo`, the `CreateFlexoConcept` action, `InnerConceptsFacet`); `TestConceptContainment`
  now writes the containment with `setContainer` / `addToContents`. Kept, as decided: the derived reads `getOwner()`,
  `getContainerFlexoConcept()`, `getEmbeddedFlexoConcepts()`, `getEmbeddedFlexoConcept(String)`, read by many `.fib` bindings.
  The review of phase 5 proved the finding of phase 3b (`PAMELA-D-9`, fixed); `TestConceptContainment.aMovedConceptCanBeRemovedAndDeleted`
  covers it.
- Checked in the application by the user (2026-11-23, Maintainer): no defect left.

**Resolution (2026-11-23).** A concept has one composite parent: `container` ↔ `contents`, lexical (its enclosing concept, or its
VirtualModel for a root concept). The owner, the flat list (`VirtualModel.getAllFlexoConcepts()`), the enclosing concept and the
nested concepts are derived from it; the former duplicated API, the `inside` clause and the inherited container are removed.
Decided on the way: a concept extending a nested one is declared in the container of its parent (`CORE-D-95`, `CORE-D-96`, a
validation error otherwise, the only report); the derived reads `getOwner()`, `getContainerFlexoConcept()`,
`getEmbeddedFlexoConcepts()` stay. Found and fixed on the way: `CORE-D-86`, `CORE-D-91`..`CORE-D-93`, `CORE-D-95`, `CORE-D-96`,
`PAMELA-D-7`, `PAMELA-D-8`, `PAMELA-D-9`, `DIAGRAM-D-5`. Left: `UI-F-4` (openflexo-ui, the container choice does not apply the
containment rule), `CORE-D-97`; not covered, as planned: VirtualModel-in-VirtualModel containment and the runtime
`FlexoConceptInstance` model.

## Resources

### CORE-F-13 — Errors of a resource, detected at the resource layer without loading it  ·  `IN PROGRESS`

**GitHub:** [openflexo-team/openflexo-core#126](https://github.com/openflexo-team/openflexo-core/issues/126)

**Problem.** A `.fml.rt` whose VirtualModel cannot be found was announced by a modal dialog. More generally the resource layer
already computes, from the metadata of the resource (`VirtualModelInfo`, cached on disk), the dependencies and the technology
adapters a resource needs, but a missing VirtualModel, required `.fml` or technology adapter was never carried by the resource.

**Done.** `FlexoResource` carries `ResourceIssue`s (`getIssues`, `hasErrors`, `getIssuesMessage`, notified as `issues` /
`issuesMessage`), set when the resource is discovered: missing VirtualModel of a VMI, missing required resource, missing model slot
class or technology adapter. A pending dependency is resolved when the resource is registered (the issue goes, a VMI gets its
VirtualModel) and dropped when the waiting resource is unregistered. The browsers show the error icon and the issues as tooltip; the
status bar of the main window shows them for the selected resource; `Validate project` lists them
(`FlexoProject.AllResourcesMustBeFreeOfIssues`, own dictionary `ProjectValidation`).

**To decide / left.**
- Issues are computed once, at discovery: not recomputed on reload, re-parse, edited `import`/`use`, or a dependency that disappears.
- An `import` whose URI is not registered is an `ERROR` (`Severity.WARNING` exists, unused).
- A VMI declaring no VirtualModel gets the subject `?`; a VMI whose XML cannot be read gets no issue.
- `Validate project` covers the resources of the project only, not those of a global resource center.
- A `use` of a missing class is reported from the metadata computed at the first parse; a later save of the unit rewrites the cached
  list without it.

**Acceptance criteria.** Opening a project whose VMI names an absent VirtualModel shows the red cross, the tooltip and the status bar
with no dialog, and nothing is loaded; adding the resource center that holds the VirtualModel clears them; `TestResourceIssues`
passes, including the late resolution of a pending dependency, a missing dependency and a missing technology adapter (not covered yet).

### CORE-F-28 — Advanced search over a set of resources (FML or technology adapter)  ·  `TODO`

**GitHub:** [openflexo-team/openflexo-core#148](https://github.com/openflexo-team/openflexo-core/issues/148)

**Problem.** The platform has no way to search across resources. The only search tool is the text finder of the FML editor (`TextFinderPanel`, in `fml-technologyadapter-ui`), which looks for a text in the document being edited. The `select … from … where` of FML queries one model from FML code. There is nothing to find, across a set of resources, a text, an element of a given type, an element with a given property value, or the places that use an element, whether the resources are FML or belong to any technology adapter.

Verified on the current `3.0` branch: no search engine, index or search API was found in `openflexo-core`, and no existing backlog entry covers it.

**Goal.** An advanced search function that runs over a set of resources (FML resources and resources of any technology adapter). The scope is wide, from free text to advanced structured queries, and the entry covers both its design and its implementation.

**Open questions.** Nothing is decided yet; the design is part of this entry.
- Kinds of search: free text in the content of resources (names, values, FML text); structured queries by type of concept, by property, by value (`name == "x"`); search for the usages or references of an element; combinations of these.
- Targets: a resource center, a selection of resources, a project, a resource repository. Whether a result can mix objects of several technology adapters (an Excel cell, an XML element, an FML concept).
- Resources that are not loaded: search in loaded resources only, or also in unloaded ones (which requires an index or a loading on demand).
- Mechanism: traversal on demand, a persistent index, or an extension of the FML query language. Whether each technology adapter provides its own search provider (an extension point).
- Query language: how queries are written and typed, and whether it is related to the FML `select … from … where`.
- Result model: what a result is (object, location, matching text), how it is ordered, how it designates the found object across technology adapters.
- Interfaces: Java API, an `fml-cli` command, an FML statement, a graphical interface in `openflexo-ui` (possibly a separate entry).
- Impacts to inventory: performance and memory (loading resources), threading and progress of a long search (see skill `long-task-progress`), persistence and freshness of an index, localization, technology adapters, and tests.

**Acceptance criteria** (to be refined once the design is chosen).
- A design note records the kinds of search, the targets, the mechanism and the query language that are chosen, with the open questions answered.
- A search runs over a set of resources of at least two technology adapters, FML included, and returns results that designate the found objects.
- Free-text and structured searches are supported as decided.
- A long search reports its progress and can be cancelled.
- Tests prove representative searches by running them.

## FML runtime errors

### CORE-F-11 — Typed FML runtime errors, raised where detected, reported once with the FML location  ·  `DONE`

**GitHub:** [openflexo-team/openflexo-core#127](https://github.com/openflexo-team/openflexo-core/issues/127)

**Problem (audit of every execution primitive, 2026-11-13).** Errors raised while FML runs are handled ad hoc:
- **Errors become values.** About 60 blocks catch `TypeMismatchException` / `NullReferenceException` / `InvocationTargetException` /
  `ReflectiveOperationException` four at a time, print the stack and go on with `null`. They are found in receivers, containers,
  matching sets, behaviour references, behaviour arguments (`BehaviourCallArgument`), the get/set of properties
  (`FlexoConceptInstance`, getters, setters, expression properties), and `where` (`FetchRequestCondition`, gives `false`). A failing `enable` /
  `visible` condition counts as true (`AbstractActionScheme.evaluateCondition`). The fault shows up later as an NPE
  (`ExecuteFlexoBehaviour`, `MatchFlexoConceptInstance`, `FinalizeMatching`), an empty `select` or a null parameter. A null in the path
  of an `if` / `while` / `for` condition is silently `false`.
- **Inconsistent wrapping.** A failure in a behaviour called from an expression is wrapped as `FMLExecutionException` → `InvocationTargetException` →
  `InvocationTargetTransformException`, then each caller unwraps it in its own way (`getCause()` loses the message, some sites wrap
  twice). The stack and the whole pretty-print of the behaviour are printed again at every nesting level
  (`FlexoBehaviourAction.executeControlGraph`, `FMLRTVirtualModelInstanceModelFactory.executeCreationScheme`).
- **Two channels.** `DefaultFlexoEditor.performAction` and `FlexoAction.doAction` without an editor print the exception and keep it in
  `getThrownException()`; callers often test only the status. A `RuntimeException` escapes `doActionInContext` and leaves the status at
  `EXECUTING_CORE`.
- **`return` treated as an error.** A plain `return` fails in a creation scheme (factory), is printed in a deletion scheme
  (`deleteWithScheme`), and is an error at the top of an fml-cli script. `ReturnException` builds a full stack trace on every `return`.
- **No location.** No runtime error names the failing statement, its line, the behaviour or the instance, although the position is
  available (`getPrettyPrintDelegate().getStartLocation()`). In the application only `NotImplementedException` reaches the user (the
  initializers of the behaviour actions); the `FMLConsole` only receives `log` statements; GINA swallows binding and button errors
  (`FIBController.handleException` is never called). fml-cli prints `getMessage()` only, gives a line for `assert` only, and its interactive
  loop ends on a `RuntimeException`.
- **Connie and PAMELA (lower layers).** Connie is permissive: an invalid binding gives null on get and only warns on set. Other
  `TransformException`s, `IllegalArgumentException` / `IllegalAccessException` of a method call, and a `ConcurrentModificationException` become null.
  Several Connie exceptions lose their message or their cause (`CONNIE-F-4`); PAMELA `ModelExecutionException` loses its cause
  (`PAMELA-D-6`).
- **Technology adapters.** 66 edition actions of the technology adapters declare no exception and return null after a warning or a
  printed stack.

Measured in `flexo-foundation`, `org.openflexo.foundation.fml.**` (grep, 2026-11-13): 370 `printStackTrace`, 15 `Thread.dumpStack`, 181
`System.out/err`, 69 `return null` within 4 lines after a `catch`. The bugs found by the audit are `CORE-D-75` to `CORE-D-79`; `CORE-D-73`
is the creation-scheme part already recorded. Not verified (read, not run): `NewFlexoConceptInstance` may run its creation scheme twice,
in the factory and again in `doAction`.

**Decided with the user (2026-11-13).**
1. Foreseen errors are checked, under `FMLExecutionException`; a defect of the platform (`FMLInternalError`) is unchecked. Revised on
   2026-11-14, before the first commit: the first decision (an unchecked root) was reversed after weighing the two. A foreseen error is a
   condition the caller can recover from, which is what a checked exception is for. Every execution method already declares
   `FMLExecutionException` (81 in the core, 45 in the adapters), so the typed errors fit the existing contract. The compiler then points at
   every caller when phase 3 makes the helpers raise instead of returning null. Against it: the execution crosses interfaces whose signature
   is fixed (the path elements of Connie, `PropertyChangeListener`, GINA, PAMELA getters). There a failure travels wrapped in a single,
   normalized way, and is unwrapped by one helper that rethrows the same object.
2. A null dereference in a condition is an error, no longer `false`.
3. In the application an error is reported in the `FMLConsole` and in a dialog.
4. FML `throw` / `try … catch` come in a late phase.
5. Connie gets a strict evaluation mode; GINA stays lenient.

**Typology.** Two axes: who is at fault (the FML or its data, the user, the platform), and whether the semantics of the language foresee the case.

```
ReturnException (checked, without stack trace)   control flow, never an error; does not leave execute()
FMLExecutionException (checked, an OpenflexoRuntimeException) carries the FML stack (frames); the plain type is the untyped form, for the throw
│                                                sites not migrated yet
├── FMLCancellation                              the user cancelled (parameters dialog, OperationCancelledException,
│                                                ActionExecutionCancelledException): compensated (undo), never reported as an error
├── FMLError (abstract) — foreseen               the FML or its data break the semantics; catchable by FML try/catch (phase 7)
│   ├── FMLNullReferenceError                    null in a path, null receiver / container / target, null condition
│   ├── FMLTypeError                             type mismatch, invalid cast, argument of the wrong type
│   ├── FMLResolutionError                       invalid binding at runtime, unknown behaviour / property / concept,
│   │                                            unresolved technology action (validation should have reported it)
│   ├── FMLAssignmentError                       target not settable
│   ├── FMLArgumentError                         missing or invalid behaviour parameter (replaces InvalidParametersException there)
│   ├── FMLCardinalityError                      UNIQUE select with several results, required role null, [1,1] broken
│   ├── FMLTechnologyError                       foreseen failure of a technology operation (missing sheet, no common
│   │                                            ancestor, duplicate URI…), raised by the adapter with its own key
│   ├── FMLHostError                             exception of Java code called from FML (target of an ITE), kept as cause
│   └── FMLUserError                             raised by FML `throw` (phase 7); FMLAssertionError for `assert` in scripts

FMLInternalError (unchecked) — unforeseen        defect of the platform (NPE, ClassCastException, IllegalStateException,
                                                 ModelExecutionException, ConcurrentModificationException in OpenFlexo code):
                                                 wrapped once at the first statement it crosses, with the FML stack; not
                                                 catchable from FML; reported as a bug (bug report dialog)
```

Both carry the FML stack through the interface `FMLExecutionFailure`.

`FMLExecutionException` stays the checked root, so existing `throws` and `catch` clauses keep their meaning; it moved from
`org.openflexo.foundation.fml.rt` to `org.openflexo.foundation.fml.rt.error`, with its hierarchy (2026-11-14, about 100 files in some fifteen
repositories: only the import changes; `ReturnException`, control flow and not an error, stays in `fml.rt`). Its untyped `new
FMLExecutionException(...)` throw sites are replaced by typed ones site by site (phases 3 and 6).

An FML stack frame holds the behaviour, the concept, the instance (its renderer), the innermost statement, the binding text, and the
line and column given by `FMLPrettyPrintDelegate.getStartLocation()` (or the pretty-print of the statement when there is no source). `getMessage()`
gives the localized message and the innermost frame; `getFMLStackTrace()` gives the whole FML stack for the console.

**Levels: where an error is raised, enriched, caught and reported.**

| Level | Where | Rule |
|---|---|---|
| L0 detection | edition action, helper, Connie in strict mode | raises the typed error where the fault is detected; never `printStackTrace`, never `return null` on error |
| L1 statement | one helper `FMLExecution.executeStatement(cg, ctx)` used by `Sequence`, `ConditionalAction`, the loops | records the innermost statement if none is set yet; removes declared variables in a `finally`; catches nothing else |
| L1' evaluation | `FMLEvaluation.evaluate(binding, ctx, owner)`, `evaluateCondition`, `assign` | replaces the four-catch blocks: TME → Type, NRE → NullReference, invalid → Resolution, not settable → Assignment, ITE (or ITTE) whose target is an `FMLExecutionException` or an `FMLInternalError` → that target rethrown as is, other ITE → Host; null condition → NullReference |
| L2 behaviour | `FlexoBehaviourAction.executeControlGraph`, the creation scheme of the factory, `deleteWithScheme`, the listeners | pushes the behaviour frame; `ReturnException` → returned value, in every kind of scheme; unforeseen `RuntimeException` → `FMLInternalError`, once; logs nothing |
| L2' calls from an expression | `FlexoBehaviourPathElement`, `CreationSchemePathElement`, `ExecuteFlexoBehaviour`, `NewFlexoConceptInstance`, `FireEvent` | the one normalized tunnel: a checked failure crosses Connie as `InvocationTargetTransformException(InvocationTargetException(failure))`, and a listener as `EventListenerFailedException`; on the other side it is unwrapped and the same object is rethrown, never wrapped again. An `FMLInternalError` crosses unwrapped |
| L3 action | `FlexoAction.doActionInContext` | catches any `Throwable`, given by `getFailure()` (`getThrownException()` keeps the checked one); the status is always set (FAILED or CANCELLED); undo is compensated before reporting |
| L4 report, the only one | `FlexoEditor` → a new `FMLErrorReporter` per editor | a failing non-embedded action is reported once: a SEVERE `FMLConsole` record with the FML stack, and a log line. Interactive editor: an "FML error" dialog ("show in console", "open in the FML editor") for an `FMLError`, the bug report dialog for an `FMLInternalError`, nothing for an `FMLCancellation`. Headless `DefaultFlexoEditor`: console and log. The editor of the tests rethrows, so a test fails loudly |

Other entry points report to `FMLErrorReporter`, console only:
- listeners: `CORE-D-47` stays, so a failing listener fails the `fire`;
- synchronization at load;
- GINA actions: `FIBController.handleException` is revived and `FlexoFIBController` routes it;
- the diagram controls, which check the outcome.

The server answers JSON {kind, key, message, FML location}, 4xx for a foreseen error and 5xx otherwise. fml-cli reports the script line
and the FML stack; its interactive loop survives a `RuntimeException`; `ExecuteDirective` writes to err.

**Phases.** Each phase is a session of its own, with its tests and a review.
1. **Core foundations.**
   - The hierarchy, the frames, the helpers `FMLExecution` and `FMLEvaluation`.
   - L2 to L4, `FMLErrorReporter`, the SEVERE records, the test editor that rethrows.
   - `ReturnException` without stack trace, and handled in every scheme.
   - The `catch (OpenflexoRuntimeException)` sites fixed before `FMLExecutionException` moves.
   - The coding conventions: no `printStackTrace` / `System.out` / `return null` on error in `fml/**`, evaluation through
     `FMLEvaluation` only, reporting at L4 only.
2. **Connie and PAMELA** (independent repositories): `CONNIE-F-4`, `PAMELA-D-6`. The version bumps are decided at that time.
3. **The core primitives.**
   - The four-catch blocks move to `FMLEvaluation`.
   - Properties, `where` and `enable` / `visible` become strict, and so do conditions.
   - The double logs are removed.
   - `CORE-D-75` to `CORE-D-79` are fixed.
   - Strict null in conditions: run fml-cli-test, openflexo-integration-tests and formod-test, list here every FML that relied on
     `false`, and fix it with explicit null checks.
   - The counts above are measured again.
4. **User interface.**
   - The dialog, and navigation from the console to the FML editor through the location of the frame.
   - A default exception handler for the initializers of the behaviour actions (no more `NotImplementedException` special case).
   - GINA and the diagram controls.
5. **fml-cli and the server.**
6. **Technology adapters**, one repository at a time, each with its own entry: the silent actions raise `FMLTechnologyError` or go
   through the helpers; `CORE-D-73` is fixed here.
7. **FML language.**
   - `throw <expr>` and `try { … } catch (<ErrorType> e) { … }` in `fml.sablecc`, the pretty-print and the semantics.
   - The `FMLError` types become FML types; `FMLInternalError` and `FMLCancellation` cannot be caught.
   - The specification in `openflexo-core/spec` is updated and regenerated.

**Phase 1 done (2026-11-14), decided with the user.**
- The typed errors are in `org.openflexo.foundation.fml.rt.error`: `FMLError` and its subclasses, and `FMLCancellation`, all under the
  checked `FMLExecutionException`; `FMLInternalError`, unchecked. All carry an `FMLStack` (interface `FMLExecutionFailure`). A failure that
  wraps one that has a stack starts with its frames. None of the ~200 `catch (OpenflexoRuntimeException)` of the workspace catches a failure that used to pass
  through it unchecked.
- `FlexoAction.getFailure()` gives any failure, checked or not; `getThrownException()` gives the checked one, foreseen errors included. The
  status is now `FAILED_EXECUTION` for any failure (`HAS_BEEN_CANCELLED` for an `FMLCancellation`).
- Reporting is done once, for the outermost action run on a thread (`FMLErrorReporter.enterAction`, a `ThreadLocal`), by
  `DefaultFlexoEditor.performAction` and by `FlexoAction.doAction()` without an editor. A nested action leaves its failure to its caller.
  A nested checked failure that the caller went on after is reported when the outermost action succeeds ("failed, and its caller went
  on"). An unforeseen failure is reported and rethrown, as before; a foreseen one stays in the status of an outermost action. This is the
  behaviour of the test editor too (it extends `DefaultFlexoEditor`): unforeseen failures fail the test, foreseen ones are read from the
  status.
- L1 is `FMLExecution.executeStatement` (`Sequence`, `if`, the loops, `while`); L2 is `FMLExecution.executeBehaviourBody`
  (`FlexoBehaviourAction.executeControlGraph`, the creation scheme of the factory, `deleteWithScheme`). They print nothing, and an
  unforeseen `RuntimeException` becomes an `FMLInternalError` at the first statement it crosses. A `return` ends a creation or a
  deletion scheme without error, and builds no stack trace. `CORE-D-76` is fixed on the way.
- A listener failure reaches the `fire` unchanged when it is an `FMLExecutionException` or unchecked (another checked one is wrapped),
  and the other listeners still run; their failures go with the first one (suppressed exceptions, printed by the report).
- After review (decided with the user):
  - An unforeseen failure is recognized through the whole cause chain (`FMLErrorReporter.isForeseen`): a `RuntimeException` that is not under an
    `InvocationTargetException` (a failure of Java code called from FML, foreseen), or an `FMLInternalError`, is a defect, logged with its
    Java stack, even when wrapped into a checked exception.
  - `AbstractAssignationAction`, `AssignationAction` and `DeleteAction` no longer wrap an unchecked exception into an untyped
    `FMLExecutionException`, and `DeleteAction` no longer swallows one. `FMLExecution.convertUnchecked` converts it once, into an
    `FMLInternalError`: it stays unchecked and propagates as before. Turning the foreseen ones (a failing Java accessor, a missing Java
    property) into the checked `FMLHostError` / `FMLResolutionError` waits for phase 3: until the `catch (OpenflexoRuntimeException) → null` of the
    getters, setters and adapters are strict, they would swallow a failure that used to reach the caller.
  - The fml-cli commands no longer print the stack of a failure that the editor reported.
  - A valued `return` in a creation scheme is an error (`FMLTypeError`); a bare `return` ends the scheme.
  - A nested failure that is not part of the failure of the outermost action is reported too.
  - The callers that read the outcome of an action they ran call `rethrowUncheckedFailure()` first: `FlexoBehaviourPathElement`,
    `CreationSchemePathElement`, `ExecuteFlexoBehaviour`, `NewFlexoConceptInstance`, `DeleteFlexoConceptInstance`, `FinalizeMatching`,
    `CreateFMLRTVirtualModelInstance`. Since foreseen errors are checked, an unchecked failure always propagates out of `doAction()`, so
    this is only a guard. The callers of other repositories read `getThrownException()`, which gives every foreseen failure: they lose
    nothing.
  - The getter and the setter of a property run through `FMLExecution.executePropertyBody`, with a frame of their own.
  - A stack keeps no model object: a statement is described when it is recorded.
- Known limits of phase 1:
  - A cancellation (`FMLCancellation`, raised by nothing yet, phase 4) is a checked failure: the callers of a cancelled nested action
    rethrow it, wrapped, and their own action ends `FAILED_EXECUTION`. The report skips it, even wrapped (`FMLErrorReporter.isCancellation`).
    The status of the callers is to be settled when phase 4 raises it. Settled in phase 4: the callers end `HAS_BEEN_CANCELLED`.
  - The report goes to the FML console and the log. The running application shows nothing more until phase 4 (`InteractiveFlexoEditor`
    unchanged), and the former `System.err` pretty-print of the failing behaviour is gone.
  - An action started by an expression (fml-cli, GINA, server) is an outermost action: it is reported, and its caller still receives the
    failure. GINA prints it again until phase 4.
  - A `ConcurrentModificationException` raised in a behaviour called from an expression is now an `FMLInternalError`; Connie
    (`BindingPath`) used to turn it into null.
  - `DeleteAction` no longer swallows an unchecked exception: a deletion path of a technology adapter that threw one silently now fails
    (`XML-D-1`, `PPTX-D-6`). The other adapters were not run.

**Phase 2 done (2026-11-14), decided with the user.**
- Connie: `CONNIE-F-4` (strict evaluation policy, unchecked `BindingEvaluationException`, messages and causes kept).
- PAMELA: `PAMELA-D-6` (`ModelExecutionException` keeps its cause).
- FML contexts stay `LENIENT`: phase 3 switches them to `STRICT`, `FMLEvaluation` converting a `BindingEvaluationException` into the
  checked `FMLError` of its kind (invalid binding → `FMLResolutionError`, not settable → `FMLAssignmentError`, illegal argument →
  `FMLTypeError`, illegal access, incomplete evaluation, transformation failure → to decide then). The FML delegating contexts must pass
  the policy on.
- To check in phase 3, before switching FML to `STRICT` (found by the review of phase 2):
  - `INCOMPLETE_EVALUATION` is thrown where an expression does not reduce to a constant; the code says that happens "very often". List the
    valid FML expressions that do not reduce before making it an error.
  - `BindingPath.getBindingValue` without context throws `INVALID_BINDING` in strict mode: check that no FML caller evaluates with a context
    it has not built yet.
  - A `BindingEvaluationException` that escapes `FMLEvaluation` becomes an `FMLInternalError` at `executeStatement`: every evaluation
    site has to go through `FMLEvaluation`, or `convertUnchecked` has to map it.

**Phase 3 done (2026-11-15), decided with the user.**
- `FMLEvaluation` (`org.openflexo.foundation.fml.rt.error`): `evaluate`, `evaluateCondition`, `assign`, `execute`, and `convert` for the sites
  that call Connie themselves. Type mismatch and invalid cast → `FMLTypeError`, null reference → `FMLNullReferenceError`, not settable →
  `FMLAssignmentError`, invalid binding → `FMLResolutionError`; an invocation whose target is an FML failure → that very object (also through
  `InvocationTargetTransformException` and `FMLFailureTunnel`), another target → `FMLHostError`; a missing Java property → `FMLResolutionError`.
  The kinds of `BindingEvaluationException`: `INVALID_BINDING`, `INCOMPLETE_EVALUATION` → `FMLResolutionError`; `NOT_SETTABLE` →
  `FMLAssignmentError`; `ILLEGAL_ARGUMENT` → `FMLTypeError`; `ILLEGAL_ACCESS` → `FMLHostError`; `TRANSFORMATION_FAILURE` by its cause
  (invalid cast → type, not settable → assignment, other → resolution); `CONCURRENT_MODIFICATION` → `FMLInternalError` (unchecked). The failure
  is located at the FML object owning the binding unless a statement was recorded already.
- `FMLExecution.convertUnchecked` throws the checked error for `AccessorInvocationException` (host), `InvalidKeyValuePropertyException`
  (resolution), `BindingEvaluationException` (its kind) and `FMLFailureTunnel` (the failure carried); any other unchecked exception stays an
  `FMLInternalError`. `FMLExecution.rethrowFailure(action)` rethrows the failure of a nested action unchanged.
- `INCOMPLETE_EVALUATION`, checked first (to check 1): in FML it fires for a ternary whose condition is not a boolean constant (null), a cast to
  an unresolved type and an invalid nested path, all faults. A null ternary condition raises a null reference in a strict evaluation
  (`FMLConditionalExpression`). No FML caller evaluates without a context (to check 2): the only null-context evaluations are static ones of the
  compilation unit, which stay lenient. Every evaluation site of the core goes through `FMLEvaluation`, and `convertUnchecked` maps what
  escapes (to check 3).
- Policies: the execution contexts are `STRICT` (`FlexoBehaviourAction`, `LocalRunTimeEvaluationContext`, the interpreter of fml-cli); the
  delegating contexts pass the policy on (`DelegatedRunTimeEvaluationContext`, `CandidateEvaluationContext` for `where` and `match`). An
  instance used itself as a context stays `LENIENT` (user interface, renderer); `FlexoConceptInstance.newLocalEvaluationContext()` gives a
  strict one.
- Properties: `getFlexoPropertyValueOrFail` / `setFlexoPropertyValueOrFail` throw the failure of a getter, a setter or an expression property
  (which gets a frame of its own); `getFlexoPropertyValue` / `setFlexoPropertyValue` stay lenient for the user interface (null and one
  warning). The path element uses the strict ones in a strict evaluation and crosses Connie through `InvocationTargetTransformException`; a
  property read through its bare name (`BindingEvaluationContext.getValue`, which declares nothing) crosses through the new unchecked
  `FMLFailureTunnel`, unwrapped by `FMLEvaluation`. The former value read by a set does not fail the set. The strict methods are the entry
  points to override (`getFlexoPropertyValueOrFail`, `setFlexoPropertyValueOrFail`, `getValue(variable, policy)`): the instances of
  openflexo-rest (`HttpFlexoConceptInstance`, `RestFlexoConceptInstance`) and openflexo-jdbc (`HbnFlexoConceptInstance`) override them instead
  of the lenient ones (decided with the user after review), so FML and the user interface both reach their mapping.
- Strict: conditions (`if`, `while`, `for`, `where`, `match`), receivers, containers, arguments, matching criteria, `@Enable` / `@Visible`
  when a scheme runs (synchronization, listeners, navigation). In the user interface a failing `@Enable` shows the behaviour disabled, a
  failing `@Visible` shows it (FINE log). A null receiver, container or concept to instantiate is an `FMLNullReferenceError`; iterating over
  `null` too. The selection by index is not made strict: indexes are not used (`VirtualModelInstance.isIndexable()` is false); to do if they
  are enabled.
- `&&` and `||` short-circuit (`FMLBinaryOperatorExpression`), so that a null check can guard a condition; the specification is updated
  (chapters 3, 7, 8, 9, 12, 13, appendix B).
- An action about to run asks its factory `isEnabledForExecution` (`FlexoAction.doActionInContext`, `DefaultFlexoEditor.performAction`,
  `InteractiveFlexoEditor.performAction` of openflexo-ui, decided with the user after review): for
  a behaviour it evaluates `@Enable` strictly, so a failing `@Enable` fails the action (a listener fails the `fire`), while `isEnabled`, asked
  by the user interface, only answers. The expressions of a behaviour argument (default value, container, list) serve the parameters dialog
  too: they go through `FMLEvaluation` and give null with a warning on failure, also when the execution uses them (a limit: the
  specification says an error). `@Enable` / `@Visible` are evaluated on the instance the behaviour is called on (the instance of its
  factory), no longer on the focused object of the action, which is the virtual model instance for `x.doIt()`. Every kind of scheme is
  concerned, deletion schemes included.
- Other choices made while implementing, to keep in mind: the local context of a virtual model instance answers that instance as its
  virtual model instance (it used to answer its owner), and its default values are evaluated in that strict local context, no longer on the
  instance itself; an expression property is always evaluated strictly, the lenient reading wrapping the failure; a behaviour called outside
  a behaviour runs with `FlexoConceptInstance.getEditor()` (which falls back on the default editor); the strict interpreter of fml-cli is
  also the base of the terminal of the application and of the REST terminal of the server; in `FlexoBehaviourPathElement` and
  `CreationSchemePathElement`, the failure of an argument now reaches the caller in a lenient context too (it was printed and gave null);
  a JVM `Error` is never converted into an FML error.
- Double logs removed: Connie no longer prints the failure of Java code it propagates (`CONNIE-F-4` follow-up), the four-catch blocks are gone
  from `fml/editionaction`, `fml/rt/editionaction`, `fml/controlgraph`, `fml/binding`, `fml/rt/action`. Left for later: `fml/ta` (the FML
  technology adapter, phase 6), the static evaluations of `FMLCompilationUnit`, `md/`, `ElementImportDeclaration`, the renderer and the
  inspector of an instance (user interface, lenient), the unused `FlexoRole.getDefaultValue(context)` / `getContainer(context)`.
- `CORE-D-75`, `CORE-D-77`, `CORE-D-78`, `CORE-D-79` are fixed (`FIXED_DEFECTS.md`); `CORE-D-80` is not (binding resolution, not error handling).
- Technology adapters: `throws FMLExecutionException` added where the compiler required it, signature only (agreed with the user): capella,
  csv, diagram, docx, emf, jdbc, json, kafka, markdown, opc-ua, oslc, owl, pptx, technology-adapters (dsl, xx), xlsx, xml, formod (b-ta).
- FML that relied on a lenient null or on eager `&&` / `||` (found by the suites):
  - core fixtures, documenting the former behaviour: `Flow.fml` (`andOperands`, `orOperands`), `Depot.fml` (`bareTool`),
    `ReceptionWithoutImport.fml` (`guestName`), `NameLookup.fml` (`bareParameter`, `bareCall`), `ExecutionFailures.fml` (`nullCondition`): the
    scripts assert the new behaviour (`ErrorKinds/`);
  - openflexo-integration-tests, fixed with explicit null checks (agreed with the user): city-mapping `Mapping.fml`, `cityOfModel1Named` and
    `cityOfModel2Named` (`where (selected.cityInModel1 != null && …)`); multi-process-challenge `MetaModel.fml`, `getTaskType`
    (`taskType != null && …`). Not explained: the multiple role `taskTypes` holds a null element in `T6_AcmeFixture`. Same pattern, not
    exercised by a null so far: `Mapping.fml` lines 238, 242, 246;
  - formod, xml-ta-test, pptx-ta-test, integration-tests: nothing.
- Revealed, not fixed: `XLSX-D-2` (openflexo-xlsx): after an external edit and a refresh, the reflected Excel slot was rebuilt over a stale
  sheet; the `NullPointerException` used to be swallowed by the container of a `select`. Seen once (`ExternalWorkbookEditTest`,
  digital-twin-demo), not reproduced in the three later runs; recorded, not investigated (decided with the user).
- Not attributed to phase 3 (failures seen in the final run, outside the suites listed in the task): markdown-ta-test
  `TestMarkdownEditionActions` (an `UnresolvedTechnologySpecificAction`, whose throw is older than this phase), diagram-ta
  `TestFMLDiagramPrettyPrint3` (a pretty-print location), capella-ta-test `TestLoadXXDocuments` (a null resource center). Not compared with
  the state before phase 3.
- Counts in `flexo-foundation`, `org.openflexo.foundation.fml.**`, comment lines excluded (before phase 3 → after): `printStackTrace` 364 → 216,
  `Thread.dumpStack` 15 → 14, `System.out/err` 168 → 163, `return null` within 4 lines after a `catch` 67 → 45.
- Tests: `TestFMLErrorKinds` (fml-cli-test, scripts `ErrorKinds/`, behaviours appended to `ExecutionFailures.fml`): one script per kind
  (null in a condition path, null condition, null ternary condition, null iteration, failing loop initializer, failing getter by name and
  through `this.`, failing expression property, null in `where`, failing `@Enable`, invalid binding, bare `new`, missing import, bare
  parameter, bare call, failure of Java code), each asserting the type, the line and the behaviour frame, and that nothing is printed to
  stderr; `&&` / `||` laziness. `TestFMLEvaluation` (flexo-foundation-test): the conversions of `FMLEvaluation` and `convertUnchecked`.
  `TestFlexoRoleCardinality`: `CORE-D-77`. Not covered by a test: `FMLAssignmentError` from FML (a target that cannot be set is rejected by
  the analysis), `CORE-D-78`, `CORE-D-79`, `@Enable` in the application (`InteractiveFlexoEditor`) and on `x.doIt()`, the overrides of
  openflexo-rest (its tests need the network). `TestBehaviourAvailability` evaluates `@Enable` on a stub instance, not strictly.
- Reviewed by `openflexo-reviewer` (2026-11-15); its findings were fixed or are recorded here. openflexo-xlsx: the debug `log` of
  `TestLoadPersonListing1/2.fmlscript` called an unresolved method and is removed (decided with the user).


**Phase 4 done (2026-11-15), decided with the user.**
- `InteractiveFlexoEditor` (openflexo-ui) runs an action like `DefaultFlexoEditor`: the outermost action of a thread reports, a nested one
  leaves its failure to its caller; the edits of a failing action are undone before the report (`actionHasBeenPerformed(action, false)`,
  also for an unchecked failure, which used to leave the recording open); the exception handler of the initializer still comes first, for
  a nested action too; the finalizer runs once the action has left its execution scope. A long-running action reports in its task. The
  dialogs always come later on the event dispatch thread (`invokeLater`), once the failed action has left its scope: an action started
  from the dialog or while it is shown is an outermost one (found by the review). No more `System.out` / `printStackTrace`.
- Presentation (`InteractiveFMLErrorReporter`, `present()` hook of `FMLErrorReporter`): a foreseen failure opens the `FMLErrorDialog` (kind,
  action, message, the FML stack one row per frame, innermost selected; "Show in console", "Open in the FML editor" on the selected frame,
  "Close"; not modal, it stays open while the user goes from frame to frame (a double click opening one) or to the console); a defect of the platform proposes the bug report (the confirmation of the uncaught exception handler, then the issue dialog),
  and is still rethrown; a cancellation shows nothing. An action started by an expression or an event (`FlexoAction.isStartedFromExpression()`:
  set by `FlexoBehaviourPathElement`, `CreationSchemePathElement`, `ExecuteFlexoBehaviour` outside a behaviour, and the listeners) goes to
  the console only, a defect too (its Java stack in the log at SEVERE: a binding may be evaluated again and again, decided after review),
  and its failure still reaches the expression; a cancelled one aborts the expression silently.
- Reported once: `FMLErrorReporter` marks what it reported (`isReported`, by identity, through the cause chain); the uncaught exception
  handler of the application and `reportToConsole` (GINA, other entry points) skip a failure already reported.
- Localized kind titles (decided: one per type, the text built by the throw site stays English): `kindKey` / `localizedKind`, keys
  `fml_*_error`, `fml_not_implemented`, `fml_internal_error` in the `General` dictionary of the core; the dialog shows the translated kind,
  the console records and the logs the English one (`kind`), so that fml-cli and the server keep a stable text (decided after review). The
  texts of the dialog are in the dictionary of flexo-ui (`FlexoUILocalization`).
- Navigation: the console record keeps the FML stack (`FMLConsole.logFailure`, `FMLLogRecord.getFMLStack()`); `FMLSourceNavigator`
  (flexo-ui), implemented by `FMLTechnologyAdapterController`, shows the compilation unit of a frame in the FML perspective and its line in
  the FML editor; the button is disabled when the active module has no FML perspective, or the frame no URI or no line. The FML console
  gets the same action on a record.
- The initializers of the behaviour actions (action, navigation, synchronization schemes in openflexo-ui; drop, link, draw-rectangle schemes
  in openflexo-diagram) no longer special-case `NotImplementedException`: the editor reports it, with the kind "Not implemented".
- GINA: `FIBController.handleException` is called by the model invocations (button action, setting the data of a widget, including a failing
  Java setter, value-changed action, click / double-click / right-click actions, table and browser actions); the reads for display are
  unchanged. Its default logs the failure once with its stack. `FlexoFIBController` routes an FML failure to `reportToConsole` and skips one
  already reported; any other failure (Java code of a controller, a binding of the component) keeps the GINA log with its Java stack.
- The diagram controls check the outcome of their action (`DrawEdgeControl`, `ContextualPalette`, `FMLControlledDiagramFloatingPalette`)
  and stop instead of going on with a missing shape or connector.
- Cancellation (known limit of phase 1, settled with the user): a cancelled initializer of a behaviour action (its parameters dialog)
  cancels the action (`FlexoAction.cancelExecution(FMLCancellation)`), whose cancellation is rethrown by its caller; for any other action an
  initializer returning false keeps the former status, and its undo recording is closed with its edits kept
  (`FlexoUndoManager.actionHasNotBeenPerformed`, decided after review); `doActionInContext` sets
  `HAS_BEEN_CANCELLED` for a cancellation anywhere in the cause chain, so every caller ends cancelled; `CreationSchemePathElement` passes a
  cancelled creation on. The edits of the outermost action are undone, nothing is reported. A cancelled initializer of an outermost action
  also closes the undo recording, which it used to leave open.
- Tests: `TestFMLErrorReporting` (flexo-foundation-test) gains the marking, `reportToConsole`, the kinds, the stack of the record, the
  cancellation of the callers, the presentation hook; `TestInteractiveFMLErrorReporting` (flexo-ui-test, UI test) checks the undo, one
  record and one presentation per failure, console only from an expression, the cancellation; `FIBWidgetFailureHandlingTest` (gina-swing,
  UI test) checks that a failing button action and a failing data set reach `handleException`. Not covered by a test: the dialog itself,
  the navigation to the FML editor, the cancelled initializer of `InteractiveFlexoEditor` (it needs a module), the diagram controls.
- Found by the review, not changed: a behaviour called from a `where` / `match` clause runs as a non-embedded nested action, which takes
  over the recording of the outer action (`FlexoUndoManager.willDo` / `hasSuccessfullyDone`): the edits of the outer action are then not
  undone when it fails, and a failing nested one undoes the whole outer recording. The other initializers keeping a `NotImplementedException`
  case (`CreateBasicVirtualModelInstanceInitializer`, `CreateDiagramInitializer`...) are not behaviour actions and are left as they are.

**Phase 5 done (2026-11-15), decided with the user.**
- fml-cli: `FMLCommandExecutionException` knows the line of the failing command (set by `FMLScript.execute`, the innermost script
  first) and the script that holds it (set by the `execute` directive); `getFailure()` gives the FML failure it stands for (its cause),
  `describe()` the text for the user: location, English kind, message and FML stack (`FMLErrorReporter.describe`). A command that cannot
  run because it is invalid throws `FMLInvalidCommandException`, `AbstractCommandInterpreter.executeCommand` too (it used to print the
  reason and return). An unchecked failure of a command in a script is wrapped with its line. The expression commands (expression,
  assignment, `assert`, `return`) go through `FMLEvaluation.convert`, so their cause is the typed `FMLError` (a strict
  `BindingEvaluationException` no longer escapes). An `assert` on a value that is not a boolean is an `FMLTypeError`.
- `FMLAssertException`: a message for every assertion (`assert failed: false`), the values of the operands of a binary one, no printed
  stack.
- Top-level `return` (decided: it ends the script successfully, the value printed): `return` did not parse in a script, the
  `ReturnException` branch of `FMLActionCommand` could not be reached. `fml.sablecc` gains `{return} kw_return expression?` in
  `fml_command`, `kw_return` is reserved in the `command` and `script` states too (decided with the user); new `FMLReturnCommand`. The
  specification (§2.5.2, chapter 12) is updated, the website pages are not regenerated.
- The interactive loop goes through `AbstractCommandInterpreter.executeAndReport`: any failure, a `RuntimeException` included, is
  described on the error stream (a defect also logged at SEVERE with its Java stack), and the loop goes on. The terminal of the
  application (`FMLTerminal`, openflexo-ui) does the same.
- `ExecuteDirective` throws its failures (to the caller, which writes them to err), naming the script; it closes its stream. A missing
  or unparsable script is an invalid command.
- `LaunchHeadlessFMLCLI` (decided): a script mode `fml-cli [--rc path] script.fmlscript`; exit 0 success (end or `return`), 1 foreseen FML
  error or failed assertion, 2 invalid script, invalid command or wrong options, 3 internal error; interactive: 0 on quit, 3 if the
  interpreter dies. `runScript` and `parseOptions` are callable from tests.
- No `printStackTrace` / `System.out` left on the paths of a failing command: `CommandParser`, `FMLScriptParser`, `Directive.evaluate`
  (its failure becomes the reason why the `service` directive is invalid), `FMLAssignation`.
- Server (decided): a failing FML action answers JSON {`kind` (English), `key` (`fml_*`, for a client to translate), `message`,
  `location` (innermost frame: `uri`, `line`, `column`, `behaviour`, `concept`, `instance`, `statement`), `stack`}, 400 for a foreseen
  error, 500 for a defect (`GenericController.fmlError`, `JsonSerializer.fmlErrorSerializer`). `GenericController.performAction` runs an
  action and answers its failure; `ConceptInstancesController.add`, `VirtualModelInstancesController.add` and `executeBehaviour` then
  stop and save nothing. `TerminalController`: an FML failure or a failed assertion answers the same JSON; a parse error or an invalid
  command stays 422. `BehavioursController` (it edits the FML, runs none) is unchanged. The English kind is the one of phase 4: the
  console, the logs, fml-cli and the server give the same stable text.
- Tests: `TestScriptFailureReporting` (fml-cli-test, scripts of `ScriptFailures/`): line and kind of a failing command, FML stack of a
  failing behaviour, assertion message, `return` and bare `return`, `execute` of a failing and of a missing script, exit codes, options.
  `TestCLICommandsExceptionManagement`: assertion messages, `assert` on a non-boolean, invalid command, the loop surviving a
  `RuntimeException`. `AutomatedTests` fails on any failure with its description. `TestFMLErrorResponses` (http-server): a failing
  behaviour answers 400 with its frame and does not save its instance, the terminal answers 400 / 422, the JSON of a defect.
- After review (decided with the user): an action not executed because it is not enabled answers 409 (kind `Not enabled`, key
  `fml_not_enabled`); a `return` in a script run by `execute` ends that script only; the terminal of the application prints and logs a
  defect of a typed command, without the bug report (as decision 9 of phase 4). Fixed after review: a missing script run by `execute` is
  located at the `execute` command; a JVM `Error` of a script gives exit 3 and a `StackOverflowError` no longer ends the shell;
  `CommandParser` keeps the cause of an unexpected failure and logs it; the failures of `load`, `ls`, `enter`, `more` are invalid
  commands (exit 2, 422), no longer FML errors; a `ModelDefinitionException` under `execute` is a defect.
- Known limits:
  - The edits a failing action made before its failure stay in memory on the server (no undo manager there) and the next successful
    request saves them: `SERVER-D-1` (openflexo-server), to fix later (decided with the user).
  - A failure evaluating the argument of a `service` directive is found when the command is parsed: an invalid command (exit 2).
  - The REST terminal answers the FML failure of a command run in a script by `execute` without the name and line of that script.
  - The JSON keeps the `resource_type` field of the other answers of the server (`FMLError`).
  - An action started by a command (a behaviour called from a script, from the terminal, or by the server) is still reported by the
    editor (console and a WARNING log), and described again by fml-cli on err, or answered by the server: two texts for one failure.
  - Exit code 3 of a script and the 500 of an endpoint are not covered by a test (no FML reaches a defect on purpose).
  - The `AutomatedTests` of other repositories (formod, city-mapping, digital-twin-demo, multi-process-challenge) still catch only
    `FMLAssertException`; another failure fails them as an error, whose message now carries the line.
  - The directives that load resources (`cd`, `enter`, `more`, `open`, `load`) still print the stack of a loading failure: not an FML
    runtime error, left.
  - `ConceptInstancesController` still turns a failed save into a `RuntimeException`.
  - Found on the way: `CORE-D-83` (the output of the commands is one static list).

**Phase 6 done (2026-11-16), decided with the user.** Inventory of the adapters (edition actions, fetch requests, factories,
silent catches) made first; one entry per repository, done one at a time, in this order: the core (`fml/ta` and the shared bases), then
the adapters of `CORE-D-73` (xlsx, xml, jdbc, rest), formod (b-ta), docx, owl, csv, diagram, emf, json, markdown, pptx, opc-ua, capella,
technology-adapters (dsl, xx), kafka, oslc, gina, odt. pdf, java, rhapsody and free-modelling-editor have no edition action.
- Scope per repository: the paths that FML execution goes through (edition actions, fetch requests, factories and builders of instances,
  instances overriding the strict accessors). The `printStackTrace` of loading and I/O code are left, and counted in the entry.
- A failure raised where the signature cannot declare it (a lambda, an accessor called by `select`) travels in `FMLFailureTunnel`, unwrapped
  where a method can declare it.
- A technology action that needs a behaviour, run elsewhere (an fml-cli command), is an `FMLTechnologyError` ("can only be executed inside
  a behaviour").
- `select` (`AbstractFetchRequest.execute`): a request that cannot be applied (its `performExecute` gives null) is an `FMLResolutionError`; a
  select with no virtual model instance to select from (`AbstractSelectFlexoConceptInstance`, `AbstractSelectVirtualModelInstance`) an
  `FMLNullReferenceError`; a `select unique` that finds several instances an `FMLCardinalityError`. The specification said one of them was
  returned without error: §10.2.1 and the user guide page "Queries with select" are rewritten (decided with the user); the website
  specification is regenerated (only `edition-actions.md` changed).
- Core done: the FML technology adapter (`CreateFlexoConcept`, `CreateFlexoBehaviour`, `CreatePrimitiveRole`,
  `CreateFlexoConceptInstanceRole`, `CreateContainedVirtualModel`, `CreateTopLevelVirtualModel`) evaluates through `FMLEvaluation`, rethrows the
  failure of its nested action (`FMLExecution.rethrowFailure`), raises `FMLCancellation`, a null container as `FMLNullReferenceError`, a
  hierarchy or resource failure as `FMLTechnologyError` (a `ModelDefinitionException` as `FMLInternalError`); `AbstractCreateResource` raises on
  a missing adapter, a null name or a null resource center; the core part of `CORE-D-73` (`AbstractAddFlexoConceptInstance`, see the entry).
- FML that relied on the former `select`: fml-cli-test `TestStock` (the guide, now one match), `PropertyInitializers` (one person),
  `TestFetchFromNullContainer` (the null case moves to `TestFMLErrorKinds`).
- Tests: `TestFMLErrorKinds` gains `uniqueSelectWithSeveralResults`, `selectFromNullModel`, `fmlAdapterActionWithNullContainer` (fixture
  `FMLAdapterFailures.fml`, the first test of the FML technology adapter).
- After review (decided with the user): `_performExecuteCreationScheme` gives the new instance to its action (`CORE-D-73`), which revealed
  `CORE-D-84` (fixed); a select from a null source raises `FMLNullReferenceError` in every adapter (each repository's entry); an inconsistent
  hierarchy stays an `FMLTechnologyError`. The cardinality message names the first three results only. To do in the repositories: five
  `Create*Resource` actions (xlsx, xml, owl, kafka, jdbc) wrap the typed errors of `AbstractCreateResource` again into an untyped
  `FMLExecutionException` (they catch `OpenflexoRuntimeException`); the `performExecute` of emf, jdbc (`AbstractPerformSQLQuery`) and rest return null,
  those of json, markdown and pptx an empty list, for a null source (rest: its select of the virtual model instance returned null; done in
  `REST-F-1`).
- openflexo-xlsx: `XLSX-F-2` (its `BACKLOG.md`), done. For it, the core gains the strict entry point `FlexoConceptInstance.getFlexoActorOrFail`
  (by default `getFlexoActor`), called by the strict readings of a role (`getFlexoPropertyValueOrFail`, `FlexoPropertyBindingVariable`,
  `FlexoPropertyPathElement`): the path element read a role through `getFlexoActor`, so an override of `getFlexoPropertyValueOrFail` was
  never reached for a role. An instance reading its actors from a technology overrides it (kept after review, decided with the user:
  roles through `getFlexoActorOrFail`, other properties through `getFlexoPropertyValueOrFail`; jdbc and rest move their reading of roles
  there in their own entries).
- openflexo-xml: `XML-F-1` (its `BACKLOG.md`), done; `XML-D-2` recorded (`AddXMLIndividual` never succeeds with a model slot). For it, the ontology assertions of `flexo-ontology` (shared with emf and owl) are strict
  (decided with the user): a failing, invalid or null assertion condition is an error, no longer taken as true; their values evaluate
  through `FMLEvaluation`. emf and owl only adapted at signature level until their own entries; there, `AddEMFObjectIndividual` and
  `AddOWLIndividual` put the new object in the model before evaluating the assertions, which can now fail: a half-built object stays (to
  fix in their entries).
- openflexo-jdbc: `JDBC-F-1` (its `BACKLOG.md`). `HbnException` is an `FMLTechnologyError`; the creation scheme of `CreateHbnObject` runs, and
  its failure is proven (`CORE-D-73`).
- openflexo-rest: `REST-F-1` (its `BACKLOG.md`). `BadCredentialsException` is an `FMLTechnologyError`; the factory of REST instances is a
  stub (`CORE-D-73` not applicable). With xlsx, xml, jdbc and rest, the adapters of `CORE-D-73` are done.
- formod (b-ta): `FORMOD-F-5` (its `BACKLOG.md`). A text that is not B still gives null from the parsing actions, tested by `BMethodology.fml`
  (decided with the user; to revisit with phase 7).
- openflexo-docx: `DOCX-F-1` (its `BACKLOG.md`).
- The other adapters in one batch (asked by the user, 2026-11-16), with the rules above, then reviewed once: `OWL-F-1`, `CSV-F-1`,
  `DIAGRAM-F-1`, `EMF-F-1`, `JSON-F-1`, `MARKDOWN-F-1`, `PPTX-F-8`, `OPCUA-F-1`, `CAPELLA-F-1`, `TA-F-1` (dsl, xx; in the `BACKLOG.md` of openflexo-technology-adapters),
  `KAFKA-F-1`, `OSLC-F-1`, `GINATA-F-1` (openflexo-gina), `ODT-F-1`. Each entry lists what was chosen beyond the rules, to validate.
  Exceptions kept to avoid breaking existing behaviour: a `GraphicalAction` value computed from a representation that does not exist yet
  (headless diagrams) leaves the feature unchanged; a missing template of an FML-controlled FIB gives null; a text that is not B gives
  null (formod).
- Not covered by new tests: the batch adapters (the existing suites run green); kafka, oslc, gina, odt have no test module.
- Left for later: `CORE-D-73` stays open for `new` of a reflected concept (null after a warning) and the concept derived from an inherited
  creation scheme; `XML-D-2` (`AddXMLIndividual` never succeeds with a model slot); the `printStackTrace` of loading and conversion code
  of every adapter (out of the scope decided with the user).
- The three failures seen before phase 3 are unchanged (same messages): markdown `TestMarkdownEditionActions` (an
  `UnresolvedTechnologySpecificAction` at the creation of the model), capella `TestLoadXXDocuments` (`CAPELLA-D-1`), diagram
  `TestFMLDiagramPrettyPrint3` (a parser position): none goes through the code changed by phase 6.
- Not checked: the running application (a browser label or a renderer that selects from a slot not resolved yet during loading now meets
  an error, no longer an empty result); the 117 `select unique` of the workspace, beyond what the suites run.
- Suites (2026-11-15): flexo-foundation-test 735, fml-cli-test 153, fml-parser 361, openflexo-integration-tests (4 projects), formod, and
  the adapters' suites green; markdown `TestMarkdownEditionActions`, capella `TestLoadXXDocuments`, diagram `TestFMLDiagramPrettyPrint3`
  red as before phase 3 (not attributed yet). ECJ compiles flexo-foundation.

**Phase 7 done (2026-11-16), decided with the user.**
- Exceptions defined in FML (asked by the user before phase 7 started): a new specialization of `FlexoConcept`,
  `FlexoException` (keyword `exception`, declared like an event; the former Java base exception `FlexoException` is now `OpenflexoRuntimeException`), instances
  `FlexoExceptionInstance`, created by `new` outside any container, as an event. An exception extends only exceptions and a concept never
  extends one (validation `ExceptionHierarchyMustBeConsistent`). Its message is its `@Renderer`, otherwise its name and the values of its
  own properties.
- `throw <expr>;` (`ThrowStatement`, built as `ReturnStatement`): a new exception instance is raised as `FMLUserError` (an `FMLError`
  carrying the instance); a caught error (an exception instance or a built-in error) is rethrown unchanged, its FML stack kept; no
  `throw "text"`. Throwing null is an `FMLNullReferenceError`. A body ending with `throw` satisfies any declared type.
- `try { } catch (T e) { } … finally { }` (`TryStatement`, `CatchClause`, itself a control graph whose binding model adds the variable,
  visible in its block only): several clauses, the first that catches runs; optional `finally`, run on every exit; no multi-catch. A clause
  names `FMLError` or one of its subtypes (visible without import, `AbstractFMLTypingSpace`, no import written back) or an FML exception:
  a built-in type catches errors of that class (`FMLError` catches FML exceptions too, the variable being the error), an FML exception its
  sub exceptions (the variable being the instance). `FMLInternalError`, `FMLCancellation` and `ReturnException` are never caught; naming
  `FMLInternalError`, `FMLCancellation` or `FMLExecutionException` is a validation error, an unreachable clause a warning. Only the thrown
  object is matched: an untyped `FMLExecutionException` wrapping an `FMLError` is not caught.
- A caught error is handled: not reported (the failed nested actions it stands for are forgotten by the execution scope,
  `FMLErrorReporter.failureHandled`), the edits made before it are kept. A caught error exposes `message`, `kind` (English kind, or the
  name of the exception) and `fmlStackTrace` (`getKind` / `getFmlStackTrace` on `FMLExecutionException`, `ExceptionInfoPathElement` on an
  exception instance, unless it declares a property of that name). The kind of an `FMLUserError` is the name of its exception
  (`fml_user_error` for the server key).
- `assert` in scripts: the failure is an `FMLAssertionError` (kind "Assertion failed", key `fml_assertion_error`), the cause of
  `FMLAssertException`, which stays the command wrapper with the line (chosen while implementing, to report: the ~25 `AutomatedTests`
  of the workspace that catch `FMLAssertException` are unchanged). `describe()` gives `Line 3: Assertion failed: x[1] == 2`; the REST
  terminal answers the condition as message.
- Leniencies of phase 6 (decided with the user): formod `CreateBPredicateFromString` / `CreateBExpressionFromString` raise
  `FMLTechnologyError` for a text that is not B (`BMethodology.fml` catches it, six places, `FORMOD-F-5`); gina-ta
  `ConfigureGINAFIBComponent` raises `FMLTechnologyError` for a missing or empty template (`GINATA-F-1`); the diagram `GraphicalAction`
  value of a representation not built yet stays lenient.
- Grammar: `kw_exception`, `kw_throw`, `kw_try`, `kw_catch`, `kw_finally` (reserved in `normal`; no FML of the workspace used them as
  names); `exception_decl`, `throw` and `try_statement` in `statement_without_trailing_substatement`. Scripts have no blocks: `try` is
  written in behaviours. Pretty-print, preserving and normalized: `} catch (T e) {`, `} finally {`.
- Specification: §5.6 (exceptions, later sections renumbered), §8.1, §8.10, §2.5.1, §12.6, §13.6, Appendix A.
- Tests: `TestFMLExceptions` (fml-cli-test, scripts `Exceptions/`, fixtures `Exceptions.fml` and `ExceptionsDefect.fml` with
  `PlatformDefect`, a Java class of the tests raising an `FMLInternalError`): catch by exact type, by super exception, by `FMLError`, first
  matching clause, no matching clause (type and frames), built-in error caught, return through a try, finally on an error, nested try,
  rethrow of an exception and of a built-in error (frames of the first throw), message without renderer, stack of a caught exception,
  uncaught exception, a caught failure of a nested call not reported (nothing on stderr), an internal error crossing `catch (FMLError e)`
  with its finally run. `TestExceptionsValidation` (flexo-foundation-test, fixtures `Exceptions.fml`, `InvalidExceptions.fml`): structure,
  binding scope of the variable, no import written back, each invalid use reported. `FMLParsingExamples/TestTryCatch.fml` in the
  pretty-print invariants (layouts, comments, empty blocks, the example of §8.10). `TestScriptFailureReporting` and http-server
  `TestFMLErrorResponses` adapted to `FMLAssertionError`.
- After review (2026-11-16): a `throw` rethrows the same error only from the catch block handling it (`FMLErrorTypes.whileHandling` /
  `isBeingHandled`); an exception kept and thrown again later is a new `FMLUserError`, with its own stack, reported again (a kept
  built-in error is rethrown and unmarked as reported); the built-in error names resolve after the `typedef` aliases of the unit; an
  exception declared in a concept is embedded in it (it was dropped, as an event still is: `CORE-D-86`); deleting a catch clause removes
  it from its try statement; the French values of the new keys are escaped (`\uXXXX`). Kept: the failure is forgotten before the catch
  block runs (a failure of the block replaces it, as in Java); the five keywords cannot be names of FML objects (`FMLObject.setName`,
  FME names); a failure of the B parser that is unchecked is a technology error (phase 6). Recorded: `CORE-D-85` (a try in a getter
  evaluated outside an action still reports the failure it catches). `ExceptionsDefect.fml` sits in the shared test resource center but
  imports a class of fml-cli-test: it only resolves there (flexo-foundation-test loads it without failing).
- `throws` (asked by the user after the first commit of phase 7, decided with the user, 2026-11-16): Java semantics. A behaviour
  declares exceptions after its arguments (`throws_clause` in every alternative of `behaviour_decl`, listeners included; keyword
  `throws`, used nowhere as a name in the workspace); `FlexoBehaviour.thrownTypes` (a PAMELA list of `Type`, which needs
  `isStringConvertable`: without it the meta-model fails to build; its adder translates to the typing space of the unit). The exceptions
  defined in FML are checked, the built-in error types unchecked (allowed in `throws` as documentation). Validation errors
  (`CheckedExceptions`): `CheckedExceptionsMustBeCaughtOrDeclared` on every statement (a `throw`, the calls of behaviours and `new` in its
  bindings, `delete`, `fire` towards the listeners of the model of the statement) unless an enclosing try block catches it or its
  behaviour declares it; a getter, a setter declare nothing; `ExpressionMayNotRaiseCheckedExceptions`; `ThrowsClauseMustBeValid` (types,
  and an override declaring more checked exceptions than the overridden behaviour). Static analysis: a call is checked against the
  behaviour it resolves to; the bindings of a statement are found through its PAMELA getters of type `DataBinding` (and those of the
  objects it embeds); a property initializer or a default value is not checked. Nothing changes at run time; scripts are not checked.
  Specification §7.1, §8.10, §2.5.1, Appendix A. Tests: `InvalidExceptions.fml` gains one case per rule, `Exceptions.fml` declares
  what it lets go, `FireCaught.fmlscript` (a listener's exception caught by the caller of `fire`).
  After review (2026-11-16): a built-in type in `throws` covers no FML exception (`throws FMLError` let an undeclared one pass);
  `delete this` runs no deletion scheme and raises nothing; `end match … unmatched:` is checked against its behaviour; the listeners of a
  `fire` include the inherited ones; the override rule leaves out creation and deletion schemes and listeners (as Java constructors); the
  commands of an fml-cli script are not checked (their validation would reject a call of a behaviour declaring an exception); an unresolved
  type in `throws` is reported as such. Limits kept: the listeners of a `fire` are those of the model of the statement, whatever their
  `from` (listeners of other models are missed, a local one listening elsewhere is counted); no precise rethrow (`throw e` of a variable
  caught as `FMLError` raises nothing checked); property initializers, argument default values, `@Enable` / `@Visible`, `@Renderer` and the
  `from` of a listener are not checked; the analysis finds the bindings of a statement by reflection on its PAMELA getters (a binding
  held otherwise is missed) and its cost in the editor is not measured.
- Left to their own entries: `CORE-F-12` (the user interface of exceptions and try statements; the factories create try statements and
  catch clauses without empty blocks, unlike the other control structures). Not covered by a test: the normalized
  pretty-print of a try statement built without source (from the user interface), `ConfigureGINAFIBComponent` (gina-ta has no test module).

Deferred from phase 1:
- `FMLEvaluation` moves to phase 3: its conversions depend on the strict mode of Connie.
- Localized messages move to phase 4.
- `InteractiveFlexoEditor` (openflexo-ui) is unchanged until phase 4.

Found by the tests of phase 1: `CORE-D-80`. In the fixture, `this.middle()` is needed.

Tests:
- `TestFMLExecutionStack` (fml-cli-test, scripts of `ExecutionStack/`) checks the frames of a failure three behaviours deep and of a failing
  creation scheme, and a `return` in creation and deletion schemes.
- `TestExecutionFailures` checks that every failure has a located innermost frame, and gains `ValuedReturnInCreationScheme`.
- `TestFMLErrorReporting` (flexo-foundation-test) checks the branches of the editor, the outermost-action scope, the no-editor path and the
  classification of failures.

**Acceptance criteria.**
- The scripts of `ExecutionFailures/` (`TestExecutionFailures`, fml-cli-test) gain one script per kind of error. Each asserts the type,
  the line of the failing statement and the frame of the behaviour, and that nothing is printed to stderr.
- An error three behaviour calls deep (through an expression, `new` and `fire`) reaches the top unwrapped, with three frames, and is
  reported once.
- A `return` in a creation or a deletion scheme is not an error.
- In the application, a failing action scheme shows one dialog, the console holds the record, and its edits are undone.
- The full suites stay green once the FML that relied on a lenient null is fixed: core through the openflexo-dev composite,
  openflexo-integration-tests, formod. The `openflexo-reviewer` agent is run on every phase.

### CORE-F-12 — User interface of FML exceptions and try statements  ·  `TODO`

**GitHub:** [openflexo-team/openflexo-core#128](https://github.com/openflexo-team/openflexo-core/issues/128)

**Problem.** `CORE-F-11` phase 7 added exceptions (`FlexoException`, keyword `exception`), `throw` and `try … catch … finally`
(`ThrowStatement`, `TryStatement`, `CatchClause`) to the language. openflexo-ui knows none of them: they show with the icon and the
inspector of their parent class (`FlexoConcept`, `EditionAction`), and nothing creates them but the FML editor.

**Options.** Icons in `FMLIconLibrary`; inspectors (`FlexoException` as `FlexoEvent.inspector`; `CatchClause` with its type and
variable; `ThrowStatement` as `ReturnStatement.inspector`), added to `TestFMLInspectors`; a creation wizard of an exception as
`CreateFlexoEvent`; the insertion of a try statement in the control graph editor.

**Acceptance criteria.** The FML perspective shows an exception and the three statements with their own icon and inspector; an
exception can be created from the browser; the inspector tests cover the new inspectors.

### CORE-F-14 — Arguments of a behaviour designated by their name  ·  `DONE`

**GitHub:** [openflexo-team/openflexo-core#129](https://github.com/openflexo-team/openflexo-core/issues/129)

**Problem.** The argument `aValue` of a behaviour `foo(String aValue)` could only be read as `parameters.aValue`, unlike the local
variables of the same behaviour, which are designated by their name.

**Decision.** An argument is a variable of the binding model of its behaviour (`FlexoBehaviourArgumentBindingVariable`), readable and
assignable by its name, as in Java. It hides a property of the concept of the same name (`this.aValue` still reaches the property); a
local variable must not have the name of an argument (validation error). `parameters.aValue` stays supported, deprecated: the
validation reports it (`LegacyParametersNotationIsDeprecated`, in `FMLObject`) and its fix rewrites the binding.

**Migration.** `MigrateLegacyParametersNotation` (fml-cli, run by the `migrateLegacyParameters` task of `openflexo-headless`, dry run by
default) rewrites the `.fml` of resource centers. The model decides, the text is edited where it must be (no re-serialization):
`parameters.a` becomes `a`; when an argument has the name of a property (`label = parameters.label`, the usual constructor pattern),
the unqualified uses of that name in the body become `this.label`, because they meant the property. FML that is not migrated keeps
working, except in that collision case, where an unqualified name now designates the argument. The generators of FML (Java code)
write the new notation, with `this.` on the property they assign.

**Resolution (2026-11-18).** Done across the repositories (commit `368ad682a` in openflexo-core, and one commit per repository whose FML
or generator changed). Tests: openflexo-core, formod, modelers, the technology adapters, openflexo-integration-tests, fme and http-server
green; `TestFMLDiagramPrettyPrint3` (diagram-ta) and `TestMarkdownEditionActions` (markdown-ta-test) were red identically before this change
(stale fixtures, fixed separately).
Accepted consequence: FML of a third party that is not migrated, or generated before this change, and that assigns a property of the name of an
argument (`label = parameters.label;`) changes meaning without any diagnostic; a variable assigned to itself (`label = label;`) is reported.
Also decided: `this.role` is accepted as the target of a role in `role = TA::Action(...)`; the deprecation fix is not offered for a name that
hides a property. Known, not fixed: the deprecation warning is shown twice per object (a rule declared on `FMLObject` is reached twice through
diamond inheritance in PAMELA).

**Left.** `.fml` that are not resources of a resource center (parsing and pretty-print inputs: `FMLParsingExamples`,
`TestFMLPrettyPrint*`) keep the legacy notation on purpose, they exercise it; the `.inspector` and `.fmlscript` that use `parameters.`
are not rewritten.

## FML language server

### CORE-F-34 — A launcher for the FML language server, over stdio or a socket  ·  `DONE`

**GitHub:** [openflexo-team/openflexo-core#161](https://github.com/openflexo-team/openflexo-core/issues/161)

**Problem (2026-12-14).** The language server of `fml-lsp` can only run inside a service manager: `LSPService` is a `FlexoService` found by
`ServiceLoader`, which opens a socket on port 5007 (fixed), accepts one client once, and is started by no application. There is no `main` and
no stdio mode, which is how VS Code, IntelliJ (LSP4IJ), Eclipse (LSP4E), Neovim or Emacs launch a language server. Testing the server
therefore needs code written for the occasion.

**Goal.** A launcher that an editor can start with a command line:
- stdio by default (the standard of LSP clients); `--port <n>` to listen on a socket instead (for a client that connects to a running server);
- an installable distribution (`installDist`), giving a script `bin/fml-lsp`;
- nothing written on the standard output in stdio mode except the protocol;
- the process ends on `exit` (with code 0 after `shutdown`, 1 otherwise); `LSPService` must not end its JVM (`CORE-D-104`).

**Out of scope.** What the server provides (completion, hover, rename by text, no parser, no diagnostics) is unchanged; completion is
`UI-F-5`. `LSPService` keeps its fixed port and its single client.

**Resolution (2026-12-15).** `FMLLanguageServerLauncher` (`fml-lsp`), installed by `installDist` as `build/install/fml-lsp/bin/fml-lsp`
(from `openflexo-dev`: `gradle :openflexo-core:fml-lsp:installDist`). Without argument it speaks over stdio; the standard output is kept for
the protocol and anything else printed there goes to the standard error. `--port <n>` listens on the loopback interface and serves one
client. The process ends on `exit` with the protocol's code, or with 1 when the client closes the connection. Checked with a JSON-RPC client
over stdio and over a socket, and with Emacs 29 (eglot, configured with the command). Left: no editor extension is provided (VS Code would
need one); the distribution carries the whole runtime classpath of `fml-lsp` (about 40 MB), although the server only needs lsp4j and
`FMLKeywords` today.

### CORE-F-35 — The FML language server analyses FML: parsing, semantics, imports, diagnostics (standalone mode)  ·  `DONE`

**GitHub:** [openflexo-team/openflexo-core#162](https://github.com/openflexo-team/openflexo-core/issues/162)

**Problem (2026-12-16).** The language server of `fml-lsp` never parses FML: it keeps the text of open documents in a map, completes with
a fixed list of keywords, hovers keywords only and renames by text substitution. It reports no error, knows no import and no type.

**Decided with the user (2026-12-16).**
1. **Standalone mode first.** The analysis is done by the server started by `FMLLanguageServerLauncher` (`CORE-F-34`), with a service
   manager of its own. The server embedded in the application (`LSPService`) is not concerned for now.
2. **The chain of the integrated FML editor is reused**, not reinvented: parse the text of the editor buffer (`FMLCompilationUnitParser`),
   merge it into the loaded unit (`updateWith`, within `TextUpdate`), `resolveUnresolvedTypes`, `manageImports`, `revalidateAllBindings`,
   validate (`VirtualModelLibrary.getFMLValidationModel()`). It is written in `fml-lsp` first; once proven, it is to be moved into the core so
   that `FMLEditorParser` (openflexo-ui) uses the same code.
3. **Technology adapters: the core only** in phase 1 (FML and FML-RT). How to add others (a distribution per product, a folder of jars
   given as an option) is decided later; until then a `use` of a technology absent from the classpath does not resolve.

**Design.**
- `initialize`: a `DefaultFlexoServiceManager` without directory watching, FML and FML-RT activated, one `DirectoryResourceCenter` per
  workspace folder of the client; resource centers are loaded in the background so that `initialize` answers at once. `LSPService` is not
  registered (it would open its own socket in the server).
- Documents: a buffer open in the editor is authoritative, in memory only; a closed document is read from the disk by the resource
  centers. The server never saves anything.
- `didOpen` / `didChange` (after a short delay): find the `CompilationUnitResource` of the file URI, run the chain on the buffer, publish
  the diagnostics of the file (`publishDiagnostics`): syntax error (`ParseException`), semantic issues and warnings
  (`SemanticAnalysisIssue` / `SemanticAnalysisWarning`), validation errors and warnings located by the pretty-print fragment of their
  object.
- A syntax error keeps the previous model and is the only diagnostic published (the parser is all or nothing, `CORE-F-29`).
- Every access to the model goes through one thread.

**Phases.**
1. Diagnostics of open documents (this entry's first step).
2. Several files: an import of an unsaved buffer, revalidation of the documents that import a changed one, `didClose` back to the disk,
   changes made outside the editor (`didChangeWatchedFiles`).
3. Features built on the model: go to definition (imports, types), hover with types, document outline. Contextual completion is `UI-F-5`.

**Acceptance criteria (phase 1).** In a workspace folder holding FML units, opening or editing a unit publishes, at the right line and
column: a syntax error; an unresolved type; a validation error. A correct unit publishes no diagnostic. Editing a buffer leaves the file
on disk unchanged. Shown by tests that drive the server through the protocol.

**Progress (2026-12-16) — phase 1 done.** Package `org.openflexo.foundation.lsp.workspace` of `fml-lsp`: `FMLWorkspace` (service manager
without `LSPService`, resource centers of the workspace folders, one model thread, analyses delayed while the text changes),
`FMLDocumentAnalyzer` (the chain of the editor, diagnostics), `TextPositions` (conversion of positions). The launcher creates a workspace;
the server embedded in the application does not. Tests: `TestFMLDiagnostics` (syntax error, unresolved type, invalid binding, duplicate
properties, each at its range; a correct unit has no error; the file on disk is unchanged). Checked with the installed `bin/fml-lsp` over
stdio on a copy of the 129 units of `TestResourceCenter/FML`: `initialize` answers in 0.4 s, the first diagnostics come 2.7 s later.
Found on the way:
- A `DirectoryResourceCenter` writes `.metadata` files next to the units of the workspace folder: the server does write into the folders of
  the user, although it saves no unit.
- The validation warnings of the integrated editor are published too, among them "has no deletion scheme" and "has no behaviours" on
  every concept: noisy in an editor that shows all warnings in a list.
- The server writes on its standard error what the platform logs while loading (about 600 lines at `INFO` for the 129 units).
- `fml-lsp` needs `flexo-foundation-rm` at run time (`CompilationUnitResourceImpl` is loaded by reflection).

Fixed after the review of phase 1 (`TestFMLWorkspaceAnalyses`, which fails on the first version: 3 then 11 listeners on the unit after 10
analyses):
- one validation report per resource, revalidated (as the editor does) and released when the document closes: a new report at each
  analysis left its listeners on every object of the unit;
- the undo manager of the server is disabled (the loading of the classpath resource centers had opened a recording that every analysis
  would have filled);
- no directory watching: `DefaultFlexoServiceManager` ignores its flag and always watches, so the server overrides
  `createResourceCenterService` (a watcher would reload a saved file in its own thread, outside the model thread);
- a closed document gets no diagnostics from an analysis still running; `setUnparseableContents` is kept up to date as in the editor.

Left for the next phases (not decided yet):
- the imports that `manageImports` adds to the model are not written back to the buffer (the editor prints the text again);
- a workspace folder is a whole resource center: opening a repository root also loads the copies in `build/` or `bin/`, with the same URIs;
- the resource centers declared on the classpath are loaded too.

**VS Code extension (2026-12-16).** `GIT-3.0/openflexo-vscode` (not a repository yet): declares the FML language (`.fml`), starts the server
given by the setting `fml.server.path` over stdio, colours FML with a TextMate grammar generated from `FMLKeywords` and `fml.sablecc`, and
has a command to restart the server. Checked in VS Code 1.105 with an isolated profile: the diagnostics of an open unit appear in the
editor and in the Problems view, and the server ends with the window.

**Decided with the user (2026-12-21) — phase 2.**
1. **Dependents.** After an analysis that changed the model of a unit (its text differs from the text last merged), the other open documents
   are analysed again with the text of their buffer, after the usual delay: simple, and right for an indirect dependency too (C imports B
   which imports A). An analysis caused by another one does not cause any.
2. **`didClose` merges the text of the disk** into the unit, through the same chain, without publishing anything, then the open documents are
   analysed again. The resource is not unloaded (the traps of `CORE-D-21`..`CORE-D-28`).
3. **The server asks the client for the file events itself** (dynamic registration of `workspace/didChangeWatchedFiles`, when the client
   supports it), so that every client gets them (VS Code, Emacs/eglot) without a change of the extension.
4. **FML units only** (`**/*.fml`). A unit changed on the disk and not open: its text is merged if it is loaded; open: ignored, the buffer
   is authoritative. Created: `fileAdded` of its resource center. Then the open documents are analysed again. Deleted: ignored, since the
   platform never removes the resource of a file deleted outside the application (`CORE-D-111`, left out of phase 2 with the user,
   2026-12-21).
5. **Left out of phase 2**: the imports added by `manageImports` (not written back to the buffer), the copies under `build/` or `bin/`
   (same URIs), the resource centers of the classpath.

**Progress (2026-12-21) — phase 2 done.** In `fml-lsp`: `FMLWorkspace` keeps the last text of each open document and, after an analysis
whose text was new and parsed, analyses the other open documents again (those analyses do not cascade; a pending analysis replaced by
another keeps its cascade); `documentClosed` merges the text of the disk (`FMLDocumentAnalyzer.merge`, the chain without validation) and
the unit is no longer modified; `filesChanged` handles the file events: a unit changed, or created again while its resource is still there
(a replacement by git or a copy), and not open, gets the text of the disk; a new unit goes to `fileAdded` of the deepest folder resource
center; a deletion is ignored (`CORE-D-111`). `FMLLanguageServer.initialized` registers `**/*.fml` when the client allows dynamic
registration, and tells the client otherwise. A unit loaded through the import of another records the text of the disk as its last text,
so that opening it does not mark it modified. Analyses are scheduled for open documents only (a document closed during a cascade is not
analysed again with its old buffer).
- Tests: `TestFMLDependentUnits` (A imports B and types a role with its concept `Item`): registration; an edit of the buffer of B, closing B
  unsaved (and not left modified), a change of the file of B, B replaced on the disk, a unit C created on the disk, each seen in the
  diagnostics of A; C, loaded through the import of A, is not modified when it is opened. 34 tests of `fml-lsp`, all green.
- Checked in VS Code 1.151 (isolated profile, local server): A follows an edit of the buffer of B and its undo, then a change of the file of
  B closed (VS Code accepts the registration and reports the events); no `.metadata` written.
- Reviewed (`openflexo-reviewer`); fixed after it: a unit replaced on the disk was never seen, a unit closed unsaved stayed modified, a
  document closed during a cascade could get its old buffer back, a file `Foo.fml` outside a directory `Foo.fml` was taken for a unit, a
  client without dynamic registration was not told, the open units were looked up again for each event.
- A role typed with a concept that the imported unit no longer has is not an error in FML: its type stays undefined, and only the warning
  "FlexoConceptInstanceRole should have a type" says so.
- Not done: a deleted unit (`CORE-D-111`); a directory reported before its file is written is looked up again only at the next event inside it;
  with a client that reports no file event, a unit changed on the disk after it was loaded through an import takes that disk text as its
  last text when it is opened (the change is then merged without marking it modified nor analysing the others again).

**Decided with the user (2026-12-21) — phase 3.**
1. **All three, in this order**, each tested before the next: the outline of the document (`documentSymbol`), the hover with types, go to
   definition.
2. **Go to definition covers the declared references and the expressions**: the type of a property or a parameter, the concept extended,
   the unit of an `import`, and the properties and behaviours named in an expression (`container.core`, `x.foo()`, `new Core::init()`),
   whose place in the text is found again from the word under the cursor (path elements have no position of their own).
3. **The hover** shows the kind, the name, the type and the unit of the object under the cursor, then its description (its `/** */`
   comment); the hover of the keywords stays.
4. Not in phase 3 (proposed, not answered yet): find references, a rename that changes the other units, contextual completion (`UI-F-5`); the completion and the rename
   by text stay as they are.
5. The object under the cursor is found by `FMLObjectNode.getFMLObjectAtLocation` (fml-parser), as the integrated editor does (`UI-F-6`);
   a target without a file (a unit in a jar) gives no definition.

**Progress (2026-12-21) — phase 3 done.** Package `org.openflexo.foundation.lsp.navigation` of `fml-lsp`; every request runs in the model
thread through `FMLWorkspace.query`, after the analysis of the document still pending, on the unit as last merged.
- Outline (`FMLOutline`, `documentSymbol`): the VirtualModel, its concepts, enums and events, their properties (with their type) and
  behaviours; range = the parsed text, selection = the name. The statements of a behaviour are left out.
- Hover (`FMLNavigation`): kind, name (the signature of a behaviour), type, the concept and the unit it is declared in, then its
  documentation comment and its `@Description`. The parser keeps no comment: `DocumentationComments` reads the `/** */` right before the
  line of the name, its annotations skipped, from the tokens of the text (strings and parentheses inside annotations do not mislead it). The
  hover of the keywords stays.
- Go to definition (`FMLReferences`): the type of a property, the return and parameter types of a behaviour, the concept extended, an
  `import` (the imported VirtualModel), and in an expression a property, a behaviour, a parameter; the occurrence of a word under the cursor
  is found by its rank in the code of the expression (string literals and comments left out), path elements having no position; the
  expression is walked in the order of the text (Connie visits the arguments of a call before the call, and does not enter them). The expressions are the PAMELA properties of type
  `DataBinding` (computed getters are not called: some have side effects). The location uses the URI the client opened the document with,
  else `file:///...`.
- While a buffer does not parse, nothing is answered (outline, hover, definition, also a definition into another open unit whose buffer
  does not parse): the model is that of an older text, at other places.
- Tests: `TestFMLNavigation` (outline, hovers, definitions in declarations and expressions, extends, parameters, a request right after an
  edit), `TestFMLNavigationEdgeCases` (a word repeated in an expression, a plain and an empty comment, a buffer that does not parse),
  `TestFMLNavigationInCalls` (calls with arguments), `TestDocumentationComments`, `TestRankOf`. 53 tests of `fml-lsp`, all green. Checked in VS Code 1.151 (outline, hover, definition).
- Reviewed (`openflexo-reviewer`); fixed after it: the first occurrence of a repeated word was always taken, a plain comment pulled in the
  documentation of an earlier declaration, an empty `/**/` broke the hover, wrong places while a buffer did not parse, a documentation lost
  behind an annotation with parentheses, the unit missing from the hover, `file:/` URIs, getters with side effects called.
- A request proper to OpenFlexo, `fml/outline`, gives the same outline with the OpenFlexo nature of each object, for the view "FML" of the
  VS Code extension (`VSCODE-F-5` in openflexo-vscode); `documentSymbol` is built from it.
- Not done: `new Core::init()` (the concept and the creation scheme) is not tested; the local variables of a behaviour; requests wait
  behind the analyses in the model thread, with no time limit and without honouring `$/cancelRequest`.

**Resolution (2026-12-21).** The three phases are done (diagnostics, several units, navigation), checked by the user in VS Code. Closed
with the user; what was left out goes to entries of their own: the workspace of the server (the imports added by `manageImports`, the
copies under `build/` or `bin/`, the resource centers of the classpath) is `CORE-F-39`; the follow-up of the navigation and of the file
events (`new Core::init()`, local variables, expressions in annotations, a comment on the line of its declaration, requests waiting behind
the analyses, a unit directory reported before its file, a client without file events) is `CORE-F-40`; find references and a rename across
units is `CORE-F-41`; contextual completion stays `UI-F-5` (openflexo-ui); a deleted unit is `CORE-D-111`.

### CORE-F-36 — The language server gets its service manager instead of creating it; `LSPService` becomes the one entry point, opt-in  ·  `DONE`

**GitHub:** [openflexo-team/openflexo-core#164](https://github.com/openflexo-team/openflexo-core/issues/164)

**Problem (2026-12-17, raised by the user).** The standalone server and the service manager are assembled the wrong way round. The
launcher creates an `FMLLanguageServer` and an `FMLWorkspace`, and `FMLWorkspace` creates its own `DefaultFlexoServiceManager` at
`initialize` (CORE-F-35): without `LSPService`, without directory watching, with undo disabled. Meanwhile `LSPService`, the
`FlexoService` meant to host the server, is not used by the standalone server, and is unsuited to it:
- it listens on a fixed socket (port 5007) for one client, while an editor starts a server over stdio;
- it is registered through `META-INF/services`, so any JVM with `fml-lsp` on its classpath (tests included) opens port 5007 at startup,
  which is why the standalone server has to exclude it.

**Goal.** One architecture, assembled in two ways:
- standalone: the launcher builds a service manager configured for a server alone in its process (no directory watching, no undo), with
  an `LSPService` over stdio; the resource centers of the workspace folders are added at `initialize`;
- embedded in the application (to be designed later: threads, two editors of the same resource): `LSPService` uses the service manager
  of the application, over a socket.

**Steps.**
1. `LSPService` is opt-in: no longer registered by `ServiceLoader`, registered explicitly by whoever wants a language server.
2. `LSPService` chooses its transport: stdio, or a socket with a configurable port (loopback only, as the launcher does).
3. `FMLWorkspace` receives the service manager instead of creating it; the configuration proper to a standalone server (no directory
   watching, no undo, the recording opened at construction closed) moves to the launcher.

**Acceptance criteria.** The tests of `fml-lsp` pass unchanged in what they check (`TestFMLDiagnostics`, `TestFMLWorkspaceAnalyses`,
`TestFMLLanguageServerProtocol`, `TestLSPService` adapted to the opt-in registration); no JVM opens port 5007 unless it registers
`LSPService`; `bin/fml-lsp` behaves as before in VS Code and Emacs.

**Decided with the user (2026-12-17).**
1. **The service manager is built before the server listens.** The launcher builds the manager of the standalone server, then registers
   `LSPService`, which starts listening: `LSPService` is a service of that manager. The cost is the construction of the manager before
   `initialize` can be answered: 450-490 ms measured with the core adapters only (FML and FML-RT activated in 3 ms).
2. **No default port.** The socket transport always takes its port (`--port` of the launcher; 0 in the tests, for a free port).
3. **The workspace of `LSPService` is optional.** Without one (the server to be embedded in the application), the server analyses nothing,
   as today, until the embedded mode is designed (threads, two editors of the same resource).
4. **Directory watching**: `DefaultFlexoServiceManager` ignores its flag (`CORE-D-109`); the standalone server keeps overriding
   `createResourceCenterService`, and the flag itself is fixed apart, since every test that passes `false` watches today.
5. **The configuration of a standalone server is a class** of `fml-lsp`, `StandaloneFMLServiceManager`, used by the launcher and the tests.

**Resolution (2026-12-17).**
- `LSPService` is no longer in `META-INF/services`; it takes an `LSPTransport` (`stdio(in, out)` or `socket(port)`, loopback, 0 for a
  free port) and an optional `FMLWorkspace`. It serves one session, once, in a daemon thread, never ends the JVM, and gives the exit code of
  the session (`awaitExitCode()`: 0 after `shutdown` then `exit`, 1 for `exit` alone, a client gone, a port in use or `stop()`). A second
  `initialize()` is refused. `stop()` also closes the workspace (its model thread). The static `createInstance`/`getInstance` are gone.
- `FMLLanguageServerLauncher.startStandaloneServer` builds a `StandaloneFMLServiceManager` (no directory watching, undo disabled), then
  registers the service with an `FMLWorkspace` that receives that manager; `main` exits with the code of the session. A manager that
  cannot be built ends the server with 1 before it listens: the client gets no message, only the log.
- `FMLWorkspace` activates FML and FML-RT when it opens the folders; a folder that cannot be opened is reported to the client and skipped,
  the others are analysed (before, a failing folder left the following ones out).
- On `exit`, the socket transport shuts down its input (the listening thread sees a clean end of stream); the stdio transport leaves the
  standard streams alone, since closing the standard input while lsp4j reads it logs a SEVERE error, and the process ends right after.
- Tests: `TestLSPService` (opt-in, socket and stdio sessions, client gone, port in use, stop, one session only, stop releases the
  workspace), `TestFMLDiagnostics` now drives the server as the launcher assembles it, `TestFMLWorkspaceAnalyses` (a failing folder). 24
  tests, all green. `bin/fml-lsp` checked with a JSON-RPC client over stdio and `--port`: diagnostics, exit code 0, no stack trace on the
  standard error; standard input closed: 1; port in use: 1. `initialize` now answers after about 1.0 s instead of 0.4 s (decision 1).
- Checked in VS Code by the user, on `mom-challenge`: diagnostics shown, an error typed appears and disappears when undone; closing VS Code
  ends the server without any stack trace (the only ones in the log are the `ClassNotFoundException` of the absent adapters, as before,
  `CORE-F-37`). Emacs not tried again: it starts the same script over stdio, the path checked with the JSON-RPC client.
- Reviewed (`openflexo-reviewer`): no proven defect; the two traced races (a `stop()` right after `accept`, the order of the exit code and
  the end of input) and the regression on a failing folder are fixed as above.
- Left: the embedded mode (`LSPService` in the application, with a workspace on its service manager) is still to be designed; the
  directory-watching flag is `CORE-D-109`.

### CORE-F-37 — The FML language server supports the technology adapters chosen by the user  ·  `DONE`

**GitHub:** [openflexo-team/openflexo-core#165](https://github.com/openflexo-team/openflexo-core/issues/165)

**Problem (2026-12-17).** The standalone server only knows the core technology adapters (FML, FML-RT, `CORE-F-35` decision 3): a unit that
uses another technology does not resolve (since `CORE-D-106` it loads, its roles, behaviours and types being reported as unresolved). The
units of `mom-challenge` use JSON, CSV, DocX and OWL, so most of their diagnostics are consequences of the missing adapters.

**Verified by an experiment (2026-12-17).** The server started with `java -cp` on the jars of the `fml-lsp` distribution plus those of
`json-ta`: the two JSON units of `mom-challenge` go from 50 and 29 errors to none; the JSON adapter is found by `ServiceLoader` at startup
and activated on demand by the `use` of the unit (`CompilationUnitResourceImpl.activateRequiredTechnologies`); an error put in the buffer
is reported alone at its line. The JSON adapter adds only 5 jars to those of the server (`json-ta`, `flexo-ontology`, three of Jackson):
the runtime classpath of the adapter module minus what the server already has.

**Constraint.** The jars of an adapter must be on the main classpath of the server JVM, not in a class loader created afterwards: the model
slot class of a `use` is loaded by `Class.forName` in `UseDeclarationNode` (fml-parser), with the class loader of fml-parser. Whoever starts
the server builds its classpath.

**Decided with the user (2026-12-17).** How the server, the adapters and the VS Code extension are built, packaged and delivered:
1. **A bundle per adapter** (`BUILD-F-10` in openflexo-buildplugin): a zip of the jars of the adapter module (without its `-ui` module)
   minus those of the core runtime (`flexo-foundation`, `fml-parser`, `flexo-foundation-rm`, which the server contains: decision G7 of
   phase 2), with a `bundle.json` manifest, built for the same OpenFlexo version as the server. The build plugin adds the
   task to every `*-ta` module; the bundle is published on Artifactory with the adapter, and copied to downloads.openflexo.org.
2. **The client builds the classpath.** The VS Code extension starts `java -cp <server jars>:<bundles>` with the launcher class, not the
   start script whose classpath is fixed. For other editors (Emacs), the start script adds the classpath given by an environment variable
   (`FML_LSP_CLASSPATH`) to its own.
3. **One VS Code extension per adapter**, declaring its bundle through a contribution point of the FML extension, plus a setting for a
   developer's local bundles; no check boxes (`VSCODE-F-1` in openflexo-vscode). The adapter extensions live in openflexo-vscode.
4. **The server is embedded in the FML extension** and needs a Java 17 or later on the machine; it is published as a distribution with a
   manifest (`CORE-F-38`), from which the extension and the bundles are built (`VSCODE-F-2`).
5. **CI/CD**: the server distribution and the bundles come from the existing Jenkins jobs through Artifactory; the extensions are built by
   a Jenkins job downstream of the adapters, `openflexo-vscode-3.0` (`VSCODE-F-3`; GitHub Actions at first, changed on 2026-12-18); snapshots go to downloads.openflexo.org, the Marketplace and Open VSX at the 3.0
   release, with versions `3.0.N` (`VSCODE-F-4`).
6. **Order.** `CORE-F-36` first: it fixes the launch contract (main class, transport, configuration of a standalone server) before the
   extension and the manifests depend on it. `BUILD-F-10` can go in parallel. Then `CORE-F-38`, this entry's start-script variable,
   `VSCODE-F-1`/`VSCODE-F-2`, `VSCODE-F-3`, `VSCODE-F-4`.
7. Not a gate: the `.metadata` files written into the workspace folders (`CORE-D-107`) and the noisy validation warnings (`CORE-D-108`)
   are defects of their own and block no publication.

**Server side of this entry.** The start script accepts `FML_LSP_CLASSPATH`; the server logs on its standard error, at startup, the
adapters it found (identifier and version), so that a missing bundle is visible in the output of the editor. Done in phase 2, with
`CORE-F-38` and `BUILD-F-10`, to check the bundles with `bin/fml-lsp` (decision G4, 2026-12-17). Implemented (2026-12-17): both start
scripts add the classpath of `FML_LSP_CLASSPATH` after their own; the server logs `technology adapters found: FML, FML@RT, CSV
(3.0-SNAPSHOT), ...`. With the bundles of JSON, CSV, DocX and OWL, the units of `mom-challenge` go from 166 errors to none: the acceptance
criterion of this entry is met on the server side; the choice of the adapters in VS Code is `VSCODE-F-1`.

**Points of attention.** Conflicting versions of a third-party library between two adapters (mostly avoided by the central versions of
`OpenFlexoThirdParty`, `BUILD-F-1`); memory of the server (512 MB may not do with OWL or EMF); an adapter whose non-UI module depends on a
UI library; an adapter that brings a resource center at run time (`owl-ta` depends on `owl-ta-rc`), which the server loads with the
other resource centers of the classpath (left open by `CORE-F-35`).

**Acceptance criteria.** With the JSON, CSV, DocX and OWL adapters chosen, the units of `mom-challenge` are analysed without any diagnostic
caused by a missing adapter; with none chosen, the server behaves as today.

**Resolution (2026-12-18).** Met on both sides. Server: `FML_LSP_CLASSPATH` in the start scripts and the list of the adapters found at
startup (above). Delivery: one bundle per adapter, published for the 24 adapters of the workspace (`BUILD-F-10`); the VS Code extension
builds the classpath from the adapter extensions that are installed and enabled (`VSCODE-F-1`), checked by the user in their own VS Code
and by the end-to-end test of `openflexo-vscode-3.0` (`VSCODE-F-3`). Left apart: the versions to align between adapters (`BUILD-F-11`).

### CORE-F-38 — The FML language server is published as a distribution with a manifest  ·  `DONE`

**GitHub:** [openflexo-team/openflexo-core#166](https://github.com/openflexo-team/openflexo-core/issues/166)

**Problem (2026-12-17).** Only the jar of `fml-lsp` is published (Artifactory, by the Jenkins job of openflexo-core); its distribution
(`installDist`, about 77 jars) exists only on the machine that built it. The VS Code extension embeds the server (`VSCODE-F-2`) and the
bundles of the adapters are the jars of an adapter minus those of the server (`BUILD-F-10`): both need the server distribution of a given
OpenFlexo version, built by the CI, and a description of it that a program can read.

**Decided with the user (2026-12-17, see `CORE-F-37`).** The server is embedded in the FML extension, not downloaded at first start; it
needs a Java 17 or later on the machine (an embedded `jlink` runtime per platform may be reconsidered at the 3.0 release). Not a `jpackage`
image: its launcher fixes the classpath, while the client adds the bundles of the adapters.

**Goal.**
- The `distZip` of `fml-lsp` (`lib/*.jar`, `bin/fml-lsp`) is published with the module, as an artifact of classifier `dist`, by the
  existing publication: the Jenkins job of openflexo-core publishes it with the jars.
- The zip holds a manifest `fml-lsp.json`: OpenFlexo version, main class, JVM options (those of the `jpackage` block), the jars with
  their Maven coordinates and their SHA-256.
- The launcher answers `--version` (OpenFlexo version, on the standard output, then ends) without starting a server.
- The launch contract (main class, `--stdio`, `--port <n>`, `FML_LSP_CLASSPATH`) is written in the README of `fml-lsp`, after `CORE-F-36`.

**Decided with the user (2026-12-17, phase 2).**
- **G1** – The manifest is written by the build plugin, from a `lspServer { }` block that only `fml-lsp` declares, with the same code and
  the same jar list format as the `bundle.json` of the adapters (`BUILD-F-10`).
- **G5** – `--version` reads the `Implementation-Version` of the jar of `fml-lsp`, set by its `build.gradle`.

**Progress (2026-12-17) — implemented, not published yet.** `fml-lsp/build.gradle` declares `lspServer { manifest = 'fml-lsp.json';
classpathVariable = 'FML_LSP_CLASSPATH' }`: `fml-lsp.json` is at the root of `build/install/fml-lsp` and of the `distZip` (root folder
`fml-lsp-<version>/`), which is published with the classifier `dist` (checked in a temporary Maven repository: `fml-lsp-<v>-dist.zip`).
The manifest lists the 77 jars as `lib/<jar>` with coordinates and SHA-256 (all checked against the zip). `bin/fml-lsp --version` prints
`fml-lsp 3.0-SNAPSHOT`. The launch contract is in `fml-lsp/README.md`. Published on 2026-12-17 by `openflexo-core-3.0` (#162, #163):
`fml-lsp-3.0-…-dist.zip` (38.6 MB) is on Artifactory next to the jar (its snapshot number is that of the previous jar, see `BUILD-F-10`).

**Acceptance criteria.** The `dist` zip of a snapshot can be fetched anonymously from maven.openflexo.org; started with the `java` and the
options of its manifest, it answers `initialize`; `--version` prints the version of the manifest.

**Resolution (2026-12-18).** Met: `openflexo-vscode-3.0` fetches the `dist` zip of `3.0-SNAPSHOT` anonymously from Artifactory, checks
every jar against `fml-lsp.json`, starts the server with the main class and the JVM options of the manifest, and its end-to-end test gets
the diagnostics of the server in VS Code (builds #2 to #4, `VSCODE-F-3`).

### CORE-F-39 — The workspace of the FML language server: imports written back, copies and classpath resource centers  ·  `DONE`

**GitHub:** [openflexo-team/openflexo-core#172](https://github.com/openflexo-team/openflexo-core/issues/172)

**Problem (2026-12-21, left out of `CORE-F-35`).** Three behaviours of the workspace of the standalone server, noted since phase 1:
- the imports that `manageImports` adds to the model during an analysis are not written back to the buffer (the integrated editor prints
  the text again), so the text of the editor and the model differ;
- a workspace folder is a whole resource center: opening the root of a repository also loads the copies of the units under `build/` or
  `bin/`, with the same URIs, and which one an import reaches depends on the order of discovery;
- the resource centers declared on the classpath (those of the core, of the adapters) are loaded too, with their own units.

**Options (not decided).** For the imports: propose them as a quick fix or an edit (`workspace/applyEdit`) rather than changing the buffer
unasked. For the copies: leave out the output folders of the build tools (a setting, or `.gitignore`), or warn when two units share a URI.
For the classpath: keep them (the units of the adapters may be imported) or load them lazily.

**Acceptance criteria.** To be written once the options are chosen with the user.

**Progress (2026-12-22) — the copies.** The server leaves out the output folders of the build tools, read from the disk: the outputs
declared by a `.classpath`, `build/` beside a Gradle build file, `target/` beside a `pom.xml` (`IgnoredFolders`). Left: the imports
written back, the resource centers of the classpath.

**Decided with the user (2026-12-23) — the imports.** Not written back: the server no longer calls `manageImports()`, which declares in the model what
printing the unit would write, since it never prints it. On 169 units of the workspace, it added the `use` of FML-RT, `java.lang.String` and
classes that a `use` already brings: nothing that the text needs. The diagnostics of these units are the same without it.

The model may still have declarations that the text does not: the load of a unit adds them, and so does the merge of a property whose type is new.
The completion took them for imported: in a unit that writes `java.util.ArrayList` in full, it proposed `ArrayList` without its `import`. It now
reads the Java imports in the text (`ImportPlace.importedClasses`), in the integrated editor too. Tests: `aClassWrittenWithItsQualifiedNameIsNotImported` and the two
that follow it, in `TestFMLCompletionRequest`.

**Decided with the user (2026-12-23) — the classpath.** Left as it is. In the published server and its four adapters, one jar declares resources, that
of OWL: the standard ontologies, which it needs, and no FML unit. To be looked at again if an adapter comes with units.

### CORE-F-40 — FML language server: follow-up of the navigation and of the file events  ·  `TODO`

**GitHub:** [openflexo-team/openflexo-core#173](https://github.com/openflexo-team/openflexo-core/issues/173)

**Problem (2026-12-21, left out of `CORE-F-35`).** What phases 2 and 3 left aside:
- go to definition is not tested on `new Core::init()` (the concept and the creation scheme), and gives nothing on the local variables of
  a behaviour;
- the expressions written in annotations (`visible=`, `enable=`, `@Renderer`, `@Inspector(derived=...)`) are not navigated: only the
  `DataBinding` PAMELA properties are read (some of these are stored as metadata, and their getters have side effects);
- a documentation comment on the line of its declaration (`/** d */ concept X`) is not read by the hover;
- the requests (hover, definition, outline) wait behind the analyses in the model thread, with no time limit, and do not honour
  `$/cancelRequest`;
- a unit directory reported before its file is written is looked up again only at the next event inside it;
- with a client that reports no file event, a unit changed on the disk after it was loaded through an import takes that disk text as its last
  text when it is opened (the change is merged without marking it modified, and the other open documents are not analysed again).

**Acceptance criteria.** Each point fixed or decided with the user, with a test through the protocol where it can be written.

### CORE-F-41 — FML language server: find references, and a rename across units  ·  `TODO`

**GitHub:** [openflexo-team/openflexo-core#174](https://github.com/openflexo-team/openflexo-core/issues/174)

**Problem (2026-12-21, left out of `CORE-F-35`).** The server finds where an object is declared (go to definition), not where it is used,
and its rename replaces text in the open document only (a provider older than the analysis).

**Goal (not decided).** `textDocument/references`: the uses of a concept, property or behaviour in the units of the workspace (types,
`extends`, expressions); `textDocument/rename` (with `prepareRename`): the same uses rewritten, in every unit, as a `WorkspaceEdit`. The
model of the platform (references by URI, the pretty-print of the units) is to be studied first: a rename may need the refactoring of the
integrated editor.

**Acceptance criteria.** To be written once the approach is chosen with the user.

### CORE-F-42 — A completion engine shared by the FML language server and the integrated FML editor  ·  `DONE`

**GitHub:** [openflexo-team/openflexo-core#175](https://github.com/openflexo-team/openflexo-core/issues/175)

**Problem (2026-12-21).** The two completions of FML share nothing. The integrated editor (`org.openflexo.fml.rstasupport` of
`fml-technologyadapter-ui`, `UI-F-5`) mixes the analysis of the caret context (`CompletionContext`), the production of the proposals and the
RSyntaxTextArea presentation in about 25 classes, and inherits from a Java editor. The language server (`CompletionProvider` of `fml-lsp`)
proposes every `FMLKeywords` and one snippet, whatever the context. Each improvement has to be written twice, and the editor one cannot
be reused by the server.

**Goal.** One neutral completion engine in the core, which knows nothing of Swing, RSyntaxTextArea or lsp4j; each front end is a thin adapter.

**Design (proposed with the user, 2026-12-21; the three points of "Decided" confirmed the same day).**
- **Request**: unit, root node of the last parse, text, character offset, trigger (invoked, character, retrigger), cancellation token.
- **Context** (`CompletionContext`), computed once per request: the `Site` (unit top level, import, `use`, concept body, behaviour
  signature, statement, expression, member after a dot, type, annotation name or value, `select … from`, `select … where`, lambda body...), the
  prefix, the range to replace, the qualifier of a binding path and its type, the `Bindable` (binding model and factory), the enclosing object.
- **Contributors** (`CompletionContributor`, a service found through `ServiceLoader`, optionally contributed by a technology adapter): each
  declares its `Site`s and writes into a sink. A case to complete is one `Site` and one contributor, tested alone. The `*PathElementCompletion`
  classes of the editor become contributors.
- **Neutral result** (`FMLCompletion`): label, kind, detail, documentation resolved on demand, insertion (range plus a template of segments:
  text, numbered placeholder, cursor; rendered as an LSP snippet or as an RSyntaxTextArea template), additional edits (automatic import),
  relevance, filter text, deprecated flag. Ordering, filtering by prefix and the cap on the number of items are done by the engine, so
  that both fronts agree.
- **Front ends**: the server maps a request through `FMLWorkspace.query` and the items to `CompletionItem` (with `completionItem/resolve`,
  trigger characters `.` `(` `@` `<`, `$/cancelRequest`); the editor wraps the items in one `AbstractCompletion` class chosen by kind.
- **Text being typed** (`a.|`, `foo(|`) does not parse: the engine works on the last good parse plus a lexical reading of the text between
  the node and the caret (prefix, qualifier, open parentheses).

**Decided (2026-12-21).**
1. Where it lives: a new module `fml-completion` of `openflexo-core` (`api` on `fml-parser` and `flexo-foundation`; no lsp4j, no Swing).
2. Split of the records: this entry for the engine, `UI-F-5` for the editor adapter and the cases of the editor, which depend on it.
3. Incomplete text: last good parse plus a lexical scan (a placeholder identifier and a re-parse stays an option if the scan is not enough).

**Progress (2026-12-21).**
- Slice 1, in the module `fml-completion`: the neutral API (`CompletionRequest`, `CompletionContext`, `Site`, `CompletionContributor`,
  `FMLCompletion`, `Insertion`/`Segment`, `CompletionResult`), `FMLCompletionEngine` (ranking by prefix and relevance, cap, cancellation, a failing
  contributor isolated), the lexical scanner that finds the `Site` of a text that does not parse, and `KeywordContributor` (the keywords valid
  at the caret, from the grammar).
- Slice 2, members after a dot (`BindingMemberContributor`): the context reads the unit of the last good parse (`UnitReader`). The object that
  holds the caret is found by the **names of the declarations around it**, read from the text being typed (model, concepts nested at any depth,
  behaviour told apart by its kind, its name and its number of arguments), never by a position of the parsed text: the text that does not parse is
  edited anywhere. Between the braces of a body the object is the control graph of the behaviour, so that its local variables are seen; a concept
  or a behaviour that is not in the unit yet (being typed) has nothing to answer, or falls back to its concept. The qualifier is typed with a
  `DataBinding` on a bindable disconnected from the model, deleted afterwards, and the members come from the binding factory: properties and
  behaviours of FML concepts first, then the fields and methods of Java types; a method is inserted as a template (`greet(who, times)`). The
  engine no longer needs the parser: a request is a unit, a text and an offset.
- Slice 3, the language server adapter (`fml-lsp`, package `completion` and `CompletionProvider`): `textDocument/completion` runs the engine in
  the model thread from the unit as last merged and the text of the buffer (`FMLWorkspace.queryForCompletion`, which, unlike `query`, answers
  when the buffer does not parse); a document the workspace cannot answer for is completed from its text alone. The items carry a text edit over
  the word at the caret, a snippet for a call, a kind, a detail and a sort order; the documentation is read from the model by
  `completionItem/resolve` (only for the last answer). Trigger characters `.` and `@`. The previous list of every keyword and the hard-coded
  `concept` snippet are gone (the snippet is to come back as a localized snippet contributor).
- Slice 4, the names that begin a path (`RootBindingContributor`): in a statement and in an expression, the variables of the binding model of the
  caret (locals, arguments, properties of the concept and of what contains it, `this`, `container`...), innermost scope first, a hidden name once;
  `parameters` is proposed struck out (spec 7.2.1). A behaviour of the same instance is not proposed bare: it does not resolve (spec 7.4), and
  `this.` proposes it.
- Slice 5, the types (`TypeContributor`, sites `TYPE` and `REFERENCE_TYPE`): the typing space of the unit (spec 4.8), where a type is written. At
  the start of a member and of a statement (a property, a local variable), in the arguments of a behaviour, a type may be primitive; after
  `extends`, `new`, `throws`, `catch (` and `select` it is a reference type (`unique` is proposed after `select`). The names are those of the unit
  (its model, its contained models, its concepts nested at any depth), of the units it imports (loaded ones, transitively), the Java types it
  imports, its `typedef`s and named imports, the language types and, where accepted, the primitive types (`void` only as the type a member
  begins with). A nested concept says where it is declared (`Box$Part`), one of another unit says which (`B$Item`); the unit's own concepts come
  first, then the imported ones, the aliases, and last the keywords.
- Slice 6, the integrated editor adapter (`UI-F-5`, package `rstasupport` of `fml-technologyadapter-ui`): the editor completes through the engine.
  `CompletionResult` carries the `Site`, so that the editor adds, by the kind of place the caret is in, what the engine does not know yet: the `use`
  declarations, the model slots and roles of a declaration, the Java classes of an import and the templates (a template replaces the keyword
  it begins with). The proposals are `EngineCompletion` (plain text) and `EngineTemplateCompletion` (a call whose arguments are places to fill in,
  in the template syntax of RSyntaxTextArea), with an icon by kind and a documentation computed when the window is shown. The position-based
  context of the editor and its path-element and variable completion classes are removed. Open: the Java-source leftovers of
  `FMLSourceCompletionProvider` (static members, local variables, jars) and the classes only they use are still there; the texts of the proposals
  are not localized yet; the editor replaces the typed prefix only, not the end of the word after the caret.
- Review of slice 6 (2026-12-21): fixed a call chosen after a dot that deleted its receiver (`first.des` became `describe(...)`), and the order of
  the engine, which RSyntaxTextArea sorted away (the rank of a proposal is now its relevance). To decide: the Java classes of the JRE are no longer
  proposed outside an `import` (they would come with their import added); the types of an imported unit are proposed transitively, as the
  resolution of the unit does today, whereas the spec (4.8) names the units the unit imports; the icons are one per kind, not those of the
  technology adapters' roles; the engine of the editor is built once, from the class loader of `fml-completion`, so a contributor shipped in a
  technology adapter jar is not found; `org.openflexo:fml-completion` is declared by coordinates in `fml-technologyadapter-ui` (no helper in the
  build plugin), and a build of `openflexo-ui` alone needs the snapshot published.
- Slice 7, the templates (`TemplateContributor`, kind `SNIPPET`): the skeletons of the editor are now the engine's, so that the language server (VS Code)
  has them too. Where a member begins: `concept`, `event`, `enum`, `action_scheme()`, `create()`, `create::…()`, `delete()`, `delete::…()`; where a
  statement begins: `log`, `for` (over an ordered collection, with an iterator), `if`, `if … else`, `do`, `while`. Each is proposed under the word that
  triggers it, next to the keyword of the same name; its places to fill in are tabulated (a place used several times, as `i` of the iterator loop,
  is one place, mirrored). A `for` is proposed for each visible collection (`for (Box box : boxes)`: the type and the collection are known), before the
  generic one. The short descriptions are those of the dictionary of the FML technology adapter (`*_template.shortDesc`), in the language of the
  platform; the documentation is the code. A request with no unit has no template. The editor no longer has its own: its two shorthand caches only
  keep the comment completions (`TODO:`, `FIXME:`), and it drops the keyword that a template replaces. Two proposals are the same only if they have the
  same label, kind, detail and text. The `*_template.description` keys (HTML) are no longer used by the code.
- Slice 8, the arguments of a call: the scanner finds the call the caret is in (what is called, the expression it is called on, the argument the caret is
  in; a keyword followed by a parenthesis, `if (`, `where (`, is not a call). The unit says what it could be calling: the behaviours and methods of that name
  on the type of the receiver, one candidate per overload (a bare call calls nothing: a behaviour of the same instance is called on `this`). In the
  arguments the names whose type fits the parameter come first (`first.describe(label, count`: `label` for the first, `count` for the second). The engine
  answers `signatureHelp`: the overloads, the first that has an argument at the caret being the active one, and the argument. The language server
  announces `(` and `,` as triggers of `textDocument/signatureHelp`. Not done: the editor does not show the signature (RSyntaxTextArea has its own
  parameter assistance); the technology actions with named arguments (`DIAGRAM::AddShape(name = …)`, spec 10.10.1) and the arguments of `new` are not
  completed; a comma inside a generic type of an argument counts as a separator.
- Slice 9, the annotations (`AnnotationContributor`): after an `@`, those that mean something for what follows the caret (spec chapter 11): the model
  (`URI`, `Version`, `Description`, `Author`, `Renderer`, `Inspector`, `UI`), a concept (the same without `URI` and `Version`), a property (`Description`), a
  behaviour (`Description`, `Visible`, `Enable`); before nothing, those of every member. The widgets of the arguments of a behaviour
  (`@UI(@TextField(…))`, `FlexoBehaviourArgument.WidgetType`) are deprecated (decided with the user, 2026-12-22): they are not proposed, and `@UI`
  only on a model or a concept, where it names a component. An annotation is inserted with its arguments to fill in, or its name only when they are already there; none is
  proposed on a statement, an argument or an enum value. `@` is a trigger of the server and of the editor. Not done: the annotations of the technology
  adapters (`@Table`, `@Property`), the named values (`@UI(default = …)`, `@Inspector(derived = …)`) and the values of the arguments.
- Slice 10, `select` and `match` (spec 10.2, 10.9): the statement being typed is read for the clause the caret is in (it rarely parses). In the
  `where` of a `select`, `selected` is a name of the type looked for, the nearest one, and its members are proposed (the candidate is added to a
  binding model of the request, released when it is answered); in the `where` of a `match`, at the start of an argument, the properties of the
  concept matched (`member = `), and no `selected`; after `=`, an ordinary expression. The keywords of the clauses are proposed where the grammar
  expects them (`from`, `with`, `in`, `where`, `unmatched`). Not done: the types of the technology adapters (`select Row(sheet = s)`), the
  parameters of `with Kind(…)`, the behaviours of `end match … unmatched:`.
- Slice 11, the technology adapters declared with `use` (`TechnologyContributor`): after `ALIAS::` the roles (in the members of a concept), the edition
  actions (in a body), the fetch requests (in a `select`) or the behaviours (`… name() with`) of the adapter; after `with` with no alias, the roles and the
  aliases; where a statement begins, the aliases (`ALIAS::`); in the parentheses of one of them, the names of its parameters (`name = `, those already
  given left out, from the `@FMLAttribute`s). The types that the model slots and their roles bring are part of the type names. Tried with the FML-RT
  adapter only (the other adapters are not on the classpath of the tests); the behaviours of an adapter are not tried. (The editor's own completion of
  these declarations was removed in slice 13.) Not done: the values of the parameters, the
  technology-specific types written with parameters (`Row(sheet = s)`).
- Slice 12, the classes of the Java platform that the unit does not import (`JavaImportContributor`): the public classes of the exported packages of
  the `java.*` modules of the running JDK, indexed once by simple name. Proposed where a type or an expression is written, once two letters of a class
  name are typed (the first a capital), after what the language and the unit know when the case is the same; each with the `import` it needs, added with
  it (after the last import, else after the last `use` or `namespace`, else before the first declaration and its documentation comment, the other comments left above). The server gives it as an
  additional edit, the editor adds it at the insertion, in the same undo. Not done: the classes of the class path other than the platform (those of the
  technology adapters); the time of the first request, which builds the index, is not measured.
- Slice 13, declaring a model slot or a role (found by the user: the model slot was missing after `with`): the model slot of an adapter is proposed
  after `with` next to its roles (it is bound to a property in the same way, spec 6.5), with its parameters; where a member begins, the templates
  `declare <ModelSlot>` and `declare <Role>` (`Type name with ALIAS::Class(required = …);`), for what the `use` declarations offer, before the type
  names. They replace those of the integrated editor, whose three classes are removed; the icons of the adapters and the HTML reference documentation
  that they showed are not kept (the documentation is the code).
- Response time (measured 2026-12-22, engine alone, JDK 17, Apple silicon, synthetic models with the FML-RT adapter and nine cases: statement, member,
  expression, type, `select … where`, call, Java class, prefix, `ALIAS::`): on 1 849 and on 9 209 lines, the median of 31 calls is 0.4 to 4.6 ms; the
  first call of a case is at most 23 ms on a cold engine, except the first Java class, 52 ms (it builds the index of the JDK). Loading the
  contributors takes 7 ms. The completion itself needs no optimization. What may be felt is elsewhere: the parse of the unit (0.3 s for 1 200 lines,
  0.9 s for 2 300, 2.9 s for 4 600, 10.6 s for 9 200: it grows faster than the text), which the language server runs in its model thread, so a
  completion asked during an analysis waits for it (`CORE-D-113`). Not measured: the path through the protocol, the editor, real models.
- Localization (2026-12-22): the only sentences that the proposals show are the descriptions of the templates and of `declare …`. Their keys are all in
  the dictionary of the FML technology adapter, in English, French and Dutch (`TestLocalizedTexts`); the two `declare_…` keys were moved there from
  FML-RT, since they were asked of the adapter of the model slot, which does not have them. The rest is code (signatures, types, annotation forms,
  placeholders such as `condition`), and the documentation that comes from the model or from the `@FML` and `@FMLAttribute` descriptions of the
  adapters, which are in English.
- Slice 14, the `use` declarations (`UseContributor`): a template for each model slot of the adapters that the unit does not use yet, `use DIAGRAM` in
  the header (before any import or typedef), or the class after `use`; the alias is the identifier of the adapter (the name of the slot when it has
  several), to change. It replaces the template of the integrated editor (`UseCompletion`, removed; its adapter icon and HTML documentation are not
  kept). It needs a unit of a last good parse: a file that never parsed has none. A qualified name being typed after `use` is not completed.
- Slice 15, the imports of FML models (`ModelImportContributor`): the units known to the platform (the resource centers, the workspace of the language
  server), by name. After `import`, the whole `["uri"];`, the address in detail; where a type or an expression is written, once two letters are typed
  (the first a capital), the name of a model that the unit does not import, with its `import` added. Nothing is loaded, so the concepts of a model that
  is not imported are not proposed, nor is the address completed inside `["…"]`, nor the named imports (`import VirtualModel Name from …`).
- Slice 16, gaps found by probing the engine (2026-12-22): `true`, `false`, `null` in expressions; the initial value of a property and the default value
  of an argument; types after `instanceof` and `as`; only events after `fire new`, exceptions after `throw new`, exceptions and built-in error types in
  `catch` and `throws`, what has instances after `select`; `get` and `set` templates in the braces of a property, and where a member begins
  the whole `get property` and `get/set property` (spec 6.7); the templates, `declare …` included, form one block after the names and the types and
  before the keywords; nothing after a name or a value
  (a site of its own, so that the help on a call stays), only instances after `delete`, only `new` and errors after `throw`. Enum values are not
  proposed: FML cannot write them yet (`CORE-F-3`). Left of the same probe: `listen`, what follows a signature (`throws`, `with`), the arguments of a
  creation scheme, the templates of the other statements and declarations, the expected type outside the arguments of a call, the non-public Java
  members, and in the integrated editor only: the Java packages after `import`, `TODO:`/`FIXME:` and the tags of documentation comments.
- Slice 17, the other templates: where a member begins, `exception`, `abstract concept`, `list property`, `expression property`, `listen` and `assert`
  (the last two only with no modifier); where a statement begins, `try`, `select`, `select unique`, `begin match` (the whole matching: the set, the loop,
  `match` and `end match`), `fire` and `throw`. Their descriptions are in the FML dictionary. `TestTemplates.everyTemplateParses` parses each template
  with its default values. Left of the probe of slice 16: what follows `listen` and a signature, the arguments of a creation scheme, the expected type
  outside the arguments of a call, the non-public Java members, and the completions of the integrated editor only.
- Slice 18: after `listen`, the events, then `from`, then an expression; after the parameters of a behaviour, `throws` and `with`; in the parentheses
  of `new Item(`, `new Item::scheme(`, the creation schemes (signature help, names that fit a parameter first); the names of the expected type come
  first after `=` (assignment, initial value of a declaration), after `return` and in `for (Type v : `. The expected type is known for a path, and for
  a declared type or a return type that is primitive, `String` or a concept: not a generic or a Java class. Members after a dot are not reordered. Left
  of the probe: the non-public Java members, and the completions of the integrated editor only.
- Slice 19, the end of the probe: the members of a plain Java type are the public ones only; in an `import`, the packages and public classes of the JDK;
  in a comment, `TODO:` and `FIXME:` (only for a word that begins with a capital, or none) and, after an `@` of a documentation comment, its tags. The
  integrated editor has no completion of its own left: everything comes from the engine (its comment and documentation providers, its two caches and
  its jar completions are removed; no jar was ever added to the latter). Left: the Java support code of `rstasupport` that the editor still uses for
  links and tooltips, to clean in `UI-F-5`.
- Review of slices 7 to 19 (2026-12-22): fixed, each with a test (`TestReviewedCases`): the dot or the at sign that ends a word of a comment opened the
  marks; the `use` alias of FML-RT was `FML@RT`, which does not parse; a `;` (or `as X`) already written was doubled; a list of Java classes cut at 30
  did not say it was incomplete and could lose `Set`; a model imported through a namespace was imported again; `get`/`set` took the first word of the
  type (`List`, `java`); no type after `match`, `end match` or in `<…>`; header declarations proposed below the annotations or above a `namespace`.
  Decided with the user: an added `import` goes above the documentation comment of the first declaration; the documentation tags include `@version`,
  `@todo` and, in braces, `{@link}` and `{@code}`; the integrated editor shows the keyword and the templates of the same name, as the language server;
  the unused `*_template.description`, `todo_template` and `fixme_template` keys are removed. Not fixed: no type in a cast `(It|`.
- Observed, to decide: a binding is parsed through the resource of its unit, so the unit of a request must be attached to its resource (always
  the case in the editor and in the server; a test must call `setResource`). Connie shows a getter-like Java method without argument as a property
  (`s.length`), and the parameters of a Java method are `arg0`, `arg1`. The binding factory also lists the non-public members of a Java class
  (`String.coder()`): not filtered yet.
- Review of slices 2 and 3 (2026-12-21): fixed a listener leak (each `DataBinding` built on the qualifier is now deleted), keywords proposed after
  a dot that follows a literal or a space, `\r` line breaks, the analysis forced at each completion (a completion no longer runs the pending
  analysis, so it no longer publishes the diagnostics of a half-typed line), the buffer used for the ranges (the one the client saw), the `@`
  trigger (no contributor yet). Fixed afterwards: the scope after an unfinished line earlier in the file (the lookup by names, above). Also open: a local declared after the caret is visible (the binding
  model of the whole body); a completion waits behind the loading of the workspace; the documentation of two overlapping answers; the shutdown
  drops the futures of the queued requests (as `query` already did).
- Not done: the propagation of `$/cancelRequest` to the engine (as for the other requests, `CORE-F-40`).

**Resolution (2026-12-23).** The engine is `fml-completion`; the language server and the integrated editor complete through it, and neither has a
completion of its own left. Checked on screen by the user, after the automated tests. Accepted as it is: the Java support code that `rstasupport`
keeps for links, tooltips and parameter assistance, its former completion classes included, is left to `UI-F-5`. Left, each to be opened again if
wanted: the propagation of `$/cancelRequest` (`CORE-F-40`), enum values (`CORE-F-3`), the types in a cast, the arguments of the technology actions
beyond their names, the technology adapters other than FML-RT (not tried), a `use` or a model import in a file that never parsed, the concepts of a
model that is not imported. The parsing time of large units is `CORE-D-113`.

**Related.** `UI-F-5` (completion of the integrated editor; this entry replaces its architecture question); `CORE-F-20` (lambdas) and
`CORE-F-21` (anonymous element of `where`), which add sites to complete; `CORE-F-35` (the workspace and `FMLDocumentQuery` the server adapter
relies on). Texts shown by the proposals follow `.claude/rules/localization.md`.

**Acceptance criteria.**
- A headless test per `Site` (text with a caret marker, expected labels) in the module of the engine.
- The server answers `textDocument/completion` and `completionItem/resolve` through the engine; a test through the protocol covers a
  context-dependent case (after a dot, a type).
- The integrated editor completes through the engine (`UI-F-5`); the old `rstasupport` completion classes are removed.
- Response time measured on a representative model; the new texts localized in English, French and Dutch.

### CORE-F-44 — The FML language server follows the folders added to and removed from the workspace of the client  ·  `DONE`

**GitHub:** [openflexo-team/openflexo-core#187](https://github.com/openflexo-team/openflexo-core/issues/187)

**Problem (2026-12-22).** The server declares no workspace folder capability and ignores `workspace/didChangeWorkspaceFolders`:
the folders are those of `initialize`. In Eclipse (`ECLIPSE-F-1` in openflexo-eclipse) one server serves every project of the
workspace: a project opened or created afterwards is not a resource center, and a closed one stays.

**Goal.** Declare the capability, add and remove the resource center of a folder on the notification.

**Resolution (2026-12-22).** `WorkspaceFoldersOptions` declared; `didChangeWorkspaceFolders` adds and removes resource centers, the
units of a removed one being unregistered from the library (`CORE-D-114`). Checked by `TestFMLWorkspaceFolders` and by the test of
openflexo-eclipse.

### CORE-F-45 — FML language server: the open file first, the workspace behind  ·  `DONE`

**GitHub:** [openflexo-team/openflexo-core#188](https://github.com/openflexo-team/openflexo-core/issues/188)

**Problem.** The diagnostics and the outline of the first file waited for the load of the whole workspace: about 8 s on a checkout of
OpenFlexo, after `CORE-D-117`.

**Done (2026-12-22, design approved the same day).** All in `fml-lsp`, without change to the platform.
- *Index* (`UnitIndex`). Before the load, the text of the units is read for their URI and what they refer to, without parsing.
- *Order* (`WorkspaceLoad`, iterator of `WorkspaceResourceCenter`). The units an open document needs are loaded first: its imports, direct
  or not, their containers and contained units. A document opened meanwhile goes to the front. The folder that holds them is loaded
  before the others.
- *Interruption* (`FMLWorkspace.runWaitingTasks`). Between two files, the load runs the waiting analyses and requests whose document is
  ready, in the model thread: no concurrency is added, and each unit is still registered once, by the platform.
- *No false error.* A document is ready when its own unit and all its imports are registered. If an import is unknown (a missing technology adapter, for
  instance), it waits for the end of the load, as before. The documents analysed early are analysed again at the end, and published if
  their diagnostics differ.
- Two units with the same URI: the last one loaded is the one kept, so they are not moved, and their document waits.
- Changes of folders and of files on the disk wait for the end of the load in progress.
- Completion on a document already analysed asks the model during the load, for half a second at most, then answers from the text.
- An analysis that ends on an error of the JVM (stack overflow) is now reported in the document; it was lost silently (`PAMELA-D-14`).

**Measured on that checkout** (260 units, core adapters only). First diagnostics and outline after 2.4 to 3.2 s, instead of about 8 s.
78 units with imports opened at once: 39 published before the end of the load, none of them changed afterwards; the final diagnostics of
the 78 are those of units opened after the load. The 39 others refer to resources of adapters that are not there (OWL, EMF, diagrams).


With nine adapters (CSV, diagram, docx, EMF, JSON, OWL, PDF, pptx, XML): first diagnostics after 6 to 7 s on two units, instead of 49.6 s on
one of them with the former server; the whole load takes about 50 s, unchanged. 30 units opened at once: 28 published before the end of the
load, with the final diagnostics of units opened after it.

**Known limit.** Loading a folder before another may change which of two resources of a technology (ontology, metamodel) with the same URI
is kept: only the units are protected. Read, not run.

### CORE-F-46 — Colouring of FML in the editors: names of imports, annotations  ·  `DONE`

**GitHub:** [openflexo-team/openflexo-core#189](https://github.com/openflexo-team/openflexo-core/issues/189)

**Problem.** In VS Code and Eclipse, a keyword in the qualified name of an import was coloured (`model` in
`org.openflexo.ta.json.model.JSONDocument`), and the annotations had the colour of the keywords.

**Done (2026-12-23).** In the grammar the editors share (`fml-lsp/src/main/editor/fml.tmLanguage.json`), as in the FML editor of the
application:
- the qualified name after `import` or `use` has no colour;
- an annotation has the scope `entity.name.function.decorator`, that of the decorators of other languages: ochre in the light themes of
  VS Code, pale yellow in the dark ones. The name of an annotation may be qualified (`@ns.Label`).

The rule `paths` is written by hand: keep it when the keywords are regenerated.
