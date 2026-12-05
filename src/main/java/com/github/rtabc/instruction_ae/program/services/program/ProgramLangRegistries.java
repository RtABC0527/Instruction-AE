package com.github.rtabc.instruction_ae.program.services.program;

import javax.annotation.Nullable;
import java.util.*;

public class ProgramLangRegistries {
        private static final Map<String, ProgramLanguage> BY_ID = new LinkedHashMap<>();
        private static final List<ProgramLanguage> ORDERED = new ArrayList<>();

        public static synchronized void register(ProgramLanguage lang) {
            if (BY_ID.putIfAbsent(lang.getID(), lang) != null) {
                throw new IllegalStateException("Duplicate language id: " + lang.getID());
            }
            ORDERED.add(lang);
        }

        @Nullable
        public static ProgramLanguage byId(String id) {
            return BY_ID.get(id);
        }

        public static List<ProgramLanguage> all() {
            return Collections.unmodifiableList(ORDERED);
        }
}
