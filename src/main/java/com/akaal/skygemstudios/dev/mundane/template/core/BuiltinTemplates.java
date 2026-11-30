package com.akaal.skygemstudios.dev.mundane.template.core;

import com.akaal.skygemstudios.dev.mundane.common.model.InputDefinition;
import com.akaal.skygemstudios.dev.mundane.common.validation.Slugs;
import com.akaal.skygemstudios.dev.mundane.common.yaml.YamlFiles;
import com.akaal.skygemstudios.dev.mundane.config.MundaneProperties;
import com.akaal.skygemstudios.dev.mundane.pipeline.dto.PipelineDefinition;
import com.akaal.skygemstudios.dev.mundane.template.dto.TemplateDefinition;
import com.akaal.skygemstudios.dev.mundane.template.dto.TemplateStatus;
import com.akaal.skygemstudios.dev.mundane.templatetest.core.DefaultTemplateTestService.TestSuite;
import com.akaal.skygemstudios.dev.mundane.templatetest.dto.TemplateTestCase;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Installs the built-in templates ({@code classpath:builtin-templates/*.yaml}, published as v1 with their tests) and
 * pipelines ({@code classpath:builtin-pipelines/*.yaml}). Each built-in is installed once - a {@code .builtins} file
 * remembers what was installed, so deleting a built-in is respected and new built-ins arrive with upgrades.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class BuiltinTemplates implements ApplicationRunner {

    private final TemplateRepository repository;
    private final YamlFiles files;
    private final MundaneProperties properties;
    private final tools.jackson.databind.json.JsonMapper json = tools.jackson.databind.json.JsonMapper.builder().build();

    /** File shape of a built-in template: the document plus optional test cases. */
    public record BuiltinTemplateFile(String name, String engine, String description, String category,
                                      List<InputDefinition> inputs, Map<String, Object> body, List<TemplateTestCase> tests) {
    }

    @Override
    public void run(ApplicationArguments args) throws IOException {
        installTemplates();
        installPipelines();
    }

    private void installTemplates() throws IOException {
        Path root = repository.root();
        Set<String> installed = installed(root, true);
        Instant now = Instant.now();
        for (Resource resource : resources("classpath:builtin-templates/*.yaml")) {
            BuiltinTemplateFile t = files.fromYaml(resource.getContentAsString(StandardCharsets.UTF_8), BuiltinTemplateFile.class);
            if (installed.contains(t.name()) || repository.exists(t.name())) {
                installed.add(t.name());
                refreshDescription(t);
                continue;
            }
            repository.saveVersion(new TemplateDefinition(t.name(), 1, t.engine(), t.description(), t.category(),
                    TemplateStatus.PUBLISHED, t.inputs() == null ? List.of() : t.inputs(), t.body(), now, now));
            if (t.tests() != null && !t.tests().isEmpty()) {
                files.writeYaml(repository.testsFile(t.name()), new TestSuite(t.tests()));
            }
            installed.add(t.name());
            log.info("Installed built-in template {}", t.name());
        }
        YamlFiles.write(root.resolve(".builtins"), String.join("\n", installed) + "\n");
    }

    private void installPipelines() throws IOException {
        Path root = properties.pipelinesDir();
        Set<String> installed = installed(root, false);
        Instant now = Instant.now();
        for (Resource resource : resources("classpath:builtin-pipelines/*.yaml")) {
            PipelineDefinition p = files.fromYaml(resource.getContentAsString(StandardCharsets.UTF_8), PipelineDefinition.class);
            String id = p.id() != null ? p.id() : Slugs.slugify(p.name(), "pipeline");
            Path file = root.resolve(id + ".yaml");
            if (installed.contains(id) || Files.exists(file)) {
                installed.add(id);
                continue;
            }
            files.writeYaml(file, new PipelineDefinition(id, p.name(), p.description(), p.variables(), p.steps(), now, now));
            installed.add(id);
            log.info("Installed built-in pipeline {} ({})", p.name(), id);
        }
        YamlFiles.write(root.resolve(".builtins"), String.join("\n", installed) + "\n");
    }

    /**
     * Built-in descriptions improve over time. When the installed v1 is still exactly the built-in (same engine, inputs and body),
     * only its description is updated - behaviour never changes and edited templates are left alone.
     */
    private void refreshDescription(BuiltinTemplateFile t) {
        repository.version(t.name(), 1).ifPresent(v1 -> {
            boolean untouched = t.engine().equals(v1.engine())
                    && json.valueToTree(t.body()).equals(json.valueToTree(v1.body()))
                    && json.valueToTree(t.inputs() == null ? List.of() : t.inputs()).equals(json.valueToTree(v1.inputs()));
            if (untouched && t.description() != null && !t.description().equals(v1.description())) {
                repository.saveVersion(new TemplateDefinition(v1.name(), v1.version(), v1.engine(), t.description(), v1.category(),
                        v1.status(), v1.inputs(), v1.body(), v1.createdAt(), v1.updatedAt()));
                log.info("Updated the description of built-in template {}", t.name());
            }
        });
    }

    /** Names already installed. Without a marker file, existing template folders count as installed. */
    private static Set<String> installed(Path root, boolean directories) throws IOException {
        Set<String> names = new LinkedHashSet<>();
        Path marker = root.resolve(".builtins");
        if (Files.exists(marker)) {
            Files.readAllLines(marker).stream().map(String::trim).filter(s -> !s.isEmpty()).forEach(names::add);
        } else if (directories && Files.isDirectory(root)) {
            try (var list = Files.list(root)) {
                list.filter(Files::isDirectory).map(p -> p.getFileName().toString()).forEach(names::add);
            }
        }
        Files.createDirectories(root);
        return names;
    }

    private static Resource[] resources(String pattern) throws IOException {
        return new PathMatchingResourcePatternResolver().getResources(pattern);
    }
}
