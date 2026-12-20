/*
 * Copyright 2026 Lauriichan
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package me.lauriichan.maven.syxmodsetup.config;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collections;

import org.apache.maven.plugins.annotations.Parameter;

public class CustomOptions {

    public static abstract class CustomOption {

        @Parameter(name = "key", required = true)
        public String key;

        public abstract boolean writeToBuilder(StringBuilder indent, StringBuilder builder);

    }

    public static class StringOption extends CustomOption {

        @Parameter(name = "value", required = true)
        public String value;

        @Override
        public boolean writeToBuilder(StringBuilder indent, StringBuilder builder) {
            builder.append('"').append(value).append('"');
            return false;
        }

    }

    public static class NumericOption extends CustomOption {

        @Parameter(name = "value", required = true)
        public BigDecimal value;

        @Override
        public boolean writeToBuilder(StringBuilder indent, StringBuilder builder) {
            builder.append(value.setScale(8, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString());
            return false;
        }

    }

    public static class ArrayOption extends CustomOption {

        @Parameter(name = "entries", required = true)
        public String[] entries;

        @Override
        public boolean writeToBuilder(StringBuilder indent, StringBuilder builder) {
            if (entries == null || entries.length == 0) {
                builder.append("[]");
                return false;
            }
            indent.append('\t');
            builder.append("[\n").append(indent);
            String entry;
            for (int i = 0; i < entries.length; i++) {
                if ((entry = entries[i]) == null) {
                    entry = "";
                }
                builder.append('"').append(entry).append('"');
                if (i + 1 != entries.length) {
                    builder.append(",\n").append(indent);
                }
            }
            indent.deleteCharAt(0);
            builder.append("\n]");
            return false;
        }

    }
    
    public static class ObjectOptionConfig extends CustomOptions {

        @Parameter(name = "key", required = true)
        public String key;
        
        public static class ObjectStartOption extends CustomOption {
            
            public ObjectStartOption(String key) {
                this.key = key;
            }

            @Override
            public boolean writeToBuilder(StringBuilder indent, StringBuilder builder) {
                indent.append('\t');
                builder.append("{");
                return true;
            }
            
        }
        
        public static class ObjectEndOption extends CustomOption {
            
            public static final ObjectEndOption INST = new ObjectEndOption();

            @Override
            public boolean writeToBuilder(StringBuilder indent, StringBuilder builder) {
                indent.deleteCharAt(0);
                return false;
            }
            
        }
                
    }

    @Parameter(name = "strings", required = false)
    public StringOption[] strings;

    @Parameter(name = "numbers", required = false)
    public NumericOption[] numbers;

    @Parameter(name = "arrays", required = false)
    public ArrayOption[] arrays;

//    @Parameter(name = "objects", required = false)
//    public ObjectOptionConfig[] objects;

    public void append(ArrayList<CustomOption> options) {
        if (strings != null && strings.length != 0) {
            Collections.addAll(options, strings);
        }
        if (numbers != null && numbers.length != 0) {
            Collections.addAll(options, numbers);
        }
        if (arrays != null && arrays.length != 0) {
            Collections.addAll(options, arrays);
        }
//        if (objects != null && objects.length != 0) {
//            for (ObjectOptionConfig object : objects) {
//                options.add(new ObjectOptionConfig.ObjectStartOption(object.key));
//                object.append(options);
//                options.add(ObjectOptionConfig.ObjectEndOption.INST);
//            }
//        }
    }

}
