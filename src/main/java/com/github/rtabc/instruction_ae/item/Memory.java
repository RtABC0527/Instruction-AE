package com.github.rtabc.instruction_ae.item;

import com.github.rtabc.instruction_ae.program.langs.ProgramLanguage;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import static com.github.rtabc.instruction_ae.init.ModItems.MEMORY;

/**
 * <pre>
 * Memory:
 *   Tag:
 *     TAG_KEY_LANG:String  //store program language
 *     TAG_KEY_TEXT:String  //store program text
 * </pre>
 * */
public class Memory extends Item {
    public static final String TAG_KEY_LANG = "lang";
    public static final String TAG_KEY_TEXT = "text";

    public Memory() {
        super(new Item.Properties().stacksTo(1));
    }

    public static String getProgramLang(ItemStack stack) {
        if(stack == null) return null;
        if(stack.isEmpty()) return null;
        if(!stack.is(MEMORY.get())) return null;
        return stack.getOrCreateTag().getString(TAG_KEY_LANG);
    }

    public static String getProgramText(ItemStack stack) {
        if(stack == null) return null;
        if(stack.isEmpty()) return null;
        if(!stack.is(MEMORY.get())) return null;
        return stack.getOrCreateTag().getString(TAG_KEY_TEXT);
    }

    public static void setProgramText(ItemStack stack, String text, ProgramLanguage lang) {
        if(stack == null) return;
        if(stack.isEmpty()) return;
        if(!stack.is(MEMORY.get())) return;
        if(lang == null) return;
        stack.getOrCreateTag().putString(TAG_KEY_TEXT, text);
        stack.getOrCreateTag().putString(TAG_KEY_LANG, lang.getID());
    }
}
