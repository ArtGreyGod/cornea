package net.coderbot.iris.test.shaderpack;

import com.google.common.collect.ImmutableList;
import net.coderbot.iris.shaderpack.include.AbsolutePackPath;
import net.coderbot.iris.shaderpack.include.FileNode;
import net.coderbot.iris.shaderpack.include.IncludeGraph;
import net.coderbot.iris.shaderpack.option.OptionSet;
import net.coderbot.iris.shaderpack.option.ProfileSet;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class IncludeAndProfileRegressionTest {
    @Test
    void topLevelParentAndMalformedIncludes() {
        AbsolutePackPath file = AbsolutePackPath.fromAbsolutePath("/main.vsh");
        assertEquals("/", file.parent().get().getPathString());
        FileNode node = new FileNode(file, ImmutableList.of("#include", "#include ",
                "#include \"", "#include \"unclosed", "#includeextra", "#include \"ok.glsl\"",
                "#include \"a.glsl\" /* c */ // tail",
                "#include \"b.glsl\" /* c */ junk /* d */",
                "#include \"c.glsl\" /* unclosed"));
        assertEquals(2, node.getIncludes().size());
        assertEquals("/ok.glsl", node.getIncludes().get(5).getPathString());
        assertEquals("/a.glsl", node.getIncludes().get(6).getPathString());
    }

    @Test
    void reportsCycleBelowAcyclicPrefix(@TempDir Path root) throws Exception {
        Files.write(root.resolve("main.vsh"), Collections.singletonList("#include \"a.glsl\""), StandardCharsets.UTF_8);
        Files.write(root.resolve("a.glsl"), Collections.singletonList("#include \"b.glsl\""), StandardCharsets.UTF_8);
        Files.write(root.resolve("b.glsl"), Collections.singletonList("#include \"a.glsl\""), StandardCharsets.UTF_8);
        IllegalStateException error = assertThrows(IllegalStateException.class, () -> new IncludeGraph(root,
                ImmutableList.of(AbsolutePackPath.fromAbsolutePath("/main.vsh"))));
        assertTrue(error.getMessage().contains("Cycle detected"));
    }

    @Test
    void diamondProfilesAreAllowedButCyclesAreRejected() {
        Map<String, List<String>> tree = new LinkedHashMap<>();
        tree.put("root", Arrays.asList("profile.left", "profile.right"));
        tree.put("left", Collections.singletonList("profile.base"));
        tree.put("right", Collections.singletonList("profile.base"));
        tree.put("base", Collections.singletonList("VALUE=1"));
        assertEquals(4, ProfileSet.fromTree(tree, OptionSet.builder().build()).size());
        tree.put("base", Collections.singletonList("profile.root"));
        assertThrows(IllegalArgumentException.class, () -> ProfileSet.fromTree(tree, OptionSet.builder().build()));
    }
}
