package org.openflexo.foundation.fml.completion;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

import java.util.List;

import org.junit.BeforeClass;
import org.junit.Test;
import org.openflexo.foundation.fml.FMLTechnologyAdapter;
import org.openflexo.foundation.test.OpenflexoTestCase;
import org.openflexo.localization.Language;
import org.openflexo.localization.LocalizedDelegate;

/** The texts of the proposals that are sentences are in the dictionary of FML, in the three languages */
public class TestLocalizedTexts extends OpenflexoTestCase {

	private static final List<String> KEYS = List.of("new_concept_template", "new_event_template", "new_enum_template",
			"new_action_scheme_template", "new_anonymous_creation_scheme_template", "new_creation_scheme_template",
			"new_anonymous_deletion_scheme_template", "new_deletion_scheme_template", "log_template", "forloop_template",
			"foriteratorloop_template", "ifcond_template", "ifelse_template", "do_template", "while_template", "get_template", "set_template", "get_property_template", "get_set_property_template", "new_exception_template", "new_abstract_concept_template", "list_property_template", "expression_property_template", "listen_template", "assert_template", "try_template", "select_template", "select_unique_template", "match_template", "fire_template", "throw_template");

	@BeforeClass
	public static void setUp() {
		instanciateTestServiceManager();
	}

	@Test
	public void everyKeyHasAValue() {
		LocalizedDelegate locales = serviceManager.getTechnologyAdapterService().getTechnologyAdapter(FMLTechnologyAdapter.class)
				.getLocales();
		for (Language language : List.of(Language.ENGLISH, Language.FRENCH, Language.DUTCH)) {
			for (String key : KEYS) {
				assertValue(locales, key + ".shortDesc", language);
			}
			assertValue(locales, "declare_model_slot_($object.simpleName)", language);
			assertValue(locales, "declare_flexo_role_($object.simpleName)", language);
		}
		assertEquals("Déclarer le ModelSlot ($object.simpleName)",
				locales.localizedForKeyAndLanguage("declare_model_slot_($object.simpleName)", Language.FRENCH, false));
	}

	/** Asked without creating anything: a key that is missing is not written in the dictionary by the test */
	private static void assertValue(LocalizedDelegate locales, String key, Language language) {
		String value = locales.localizedForKeyAndLanguage(key, language, false);
		assertNotNull(key + " " + language, value);
		assertEquals(key + " " + language, false, value.equals(key));
	}
}
