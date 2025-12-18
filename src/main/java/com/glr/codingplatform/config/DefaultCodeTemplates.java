package com.glr.codingplatform.config;

import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

/**
 * Default code templates for common languages
 * These are used as fallback when a problem doesn't have language-specific templates
 */
@Component
public class DefaultCodeTemplates {
    
    private final Map<Integer, String> defaultTemplates;
    
    public DefaultCodeTemplates() {
        defaultTemplates = new HashMap<>();
        initializeDefaultTemplates();
    }
    
    private void initializeDefaultTemplates() {
        // Python 3 (Language ID: 71)
        defaultTemplates.put(71, 
            "def solve():\n" +
            "    # {{USER_CODE}}\n" +
            "    pass\n" +
            "\n" +
            "# Read input\n" +
            "# Add your input reading logic here\n" +
            "\n" +
            "# Call function\n" +
            "result = solve()\n" +
            "print(result)"
        );
        
        // Java (Language ID: 62)
        defaultTemplates.put(62,
            "import java.util.*;\n" +
            "\n" +
            "public class Solution {\n" +
            "    public static void solve() {\n" +
            "        // {{USER_CODE}}\n" +
            "    }\n" +
            "    \n" +
            "    public static void main(String[] args) {\n" +
            "        Scanner sc = new Scanner(System.in);\n" +
            "        // Add your input reading logic here\n" +
            "        solve();\n" +
            "    }\n" +
            "}"
        );
        
        // C++ (Language ID: 54)
        defaultTemplates.put(54,
            "#include <bits/stdc++.h>\n" +
            "using namespace std;\n" +
            "\n" +
            "void solve() {\n" +
            "    // {{USER_CODE}}\n" +
            "}\n" +
            "\n" +
            "int main() {\n" +
            "    // Add your input reading logic here\n" +
            "    solve();\n" +
            "    return 0;\n" +
            "}"
        );
        
        // JavaScript (Language ID: 63)
        defaultTemplates.put(63,
            "function solve() {\n" +
            "    // {{USER_CODE}}\n" +
            "}\n" +
            "\n" +
            "// Read input\n" +
            "// Add your input reading logic here\n" +
            "\n" +
            "// Call function\n" +
            "const result = solve();\n" +
            "console.log(result);"
        );
        
        // C (Language ID: 50)
        defaultTemplates.put(50,
            "#include <stdio.h>\n" +
            "\n" +
            "void solve() {\n" +
            "    // {{USER_CODE}}\n" +
            "}\n" +
            "\n" +
            "int main() {\n" +
            "    // Add your input reading logic here\n" +
            "    solve();\n" +
            "    return 0;\n" +
            "}"
        );

        // Go (Language ID: 60)
        defaultTemplates.put(60,
            "package main\n" +
            "\n" +
            "import \"fmt\"\n" +
            "\n" +
            "func solve() {\n" +
            "    // {{USER_CODE}}\n" +
            "}\n" +
            "\n" +
            "func main() {\n" +
            "    // Add your input reading logic here\n" +
            "    solve()\n" +
            "}\n"
        );

        // C# (.NET) (Language ID: 51)
        defaultTemplates.put(51,
            "using System;\n" +
            "\n" +
            "public class Program\n" +
            "{\n" +
            "    public static void Solve()\n" +
            "    {\n" +
            "        // {{USER_CODE}}\n" +
            "    }\n" +
            "\n" +
            "    public static void Main(string[] args)\n" +
            "    {\n" +
            "        // Add your input reading logic here\n" +
            "        Solve();\n" +
            "    }\n" +
            "}\n"
        );
    }
    
    /**
     * Get default template for a language
     * @param languageId Judge0 language ID
     * @return Default template or null if not available
     */
    public String getDefaultTemplate(Integer languageId) {
        return defaultTemplates.get(languageId);
    }
    
    /**
     * Get all default templates
     */
    public Map<Integer, String> getAllDefaultTemplates() {
        return new HashMap<>(defaultTemplates);
    }
    
    /**
     * Check if default template exists for language
     */
    public boolean hasDefaultTemplate(Integer languageId) {
        return defaultTemplates.containsKey(languageId);
    }
}

