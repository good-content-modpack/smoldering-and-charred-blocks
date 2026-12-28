import importlib.util
from pathlib import Path
import unittest

SPEC = importlib.util.spec_from_file_location('check_reflection', Path(__file__).with_name('check-reflection.py'))
GUARD = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(GUARD)


class ReflectionBoundaryTest(unittest.TestCase):
    def locations(self, source, kotlin=False):
        return {line for line, _ in GUARD.violations_in(source, kotlin)}

    def test_java_calls_and_references_but_not_comments_or_strings(self):
        self.assertEqual({1, 2, 3}, self.locations('''Class.forName(name);
lookup::getDeclaredFields;
Class :: getMethods;
// Class::forName
String caption = "Class::getMethods";
widget::render;
'''))

    def test_kotlin_typed_and_inferred_class_properties_not_unrelated_names(self):
        self.assertEqual({2, 4, 5, 6}, self.locations('''fun probe(type: Class<*>, worker: Worker) {
    println(type.declaredMethods)
    val inferred = String::class.java
    println(inferred.fields)
    println(String::class.javaObjectType.constructors)
    println(worker.javaClass.superclass)
    println(worker.fields)
}''', True))

    def test_kotlin_nested_and_raw_templates_keep_only_executing_code(self):
        source = '\n'.join([
            'val literal = "Class.forName(ignored)"',
            'val escaped = "\\${Class.forName(ignored)}"',
            'val active = "before ${',
            '    if (any) Class.forName(name) else "${ Class::getFields }"',
            '} after"',
            'val raw = """literal Class::getFields ${',
            '   /* ignored Class::forName */ Class::forName',
            '}"""',
        ])
        self.assertEqual({4, 7}, self.locations(source, True))


if __name__ == '__main__':
    unittest.main()
