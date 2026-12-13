package xyz.wagyourtail.doclet.tsdoclet.parsers;

import xyz.wagyourtail.StringHelpers;

import javax.lang.model.element.Element;
import javax.lang.model.element.Name;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import java.util.regex.Pattern;
import java.util.LinkedHashSet;
import java.util.LinkedHashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.Map;

public class EventParser extends AbstractParser {
    protected final String name;
    protected final boolean cancellable;

    public EventParser(TypeElement type, String name, boolean cancellable) {
        super(type);
        this.name = name;
        this.isPackage = false;
        this.cancellable = cancellable;
    }

    public String getName() {
        return name;
    }

    @Override
    public String genTSInterface() {
        Set<Element> fields = new LinkedHashSet<>();
        Set<Element> methods = new LinkedHashSet<>();

        for (Element el : type.getEnclosedElements()) {
            if (checkModifier(el, false)) {
                switch (el.getKind()) {
                    case FIELD, ENUM_CONSTANT -> fields.add(el);
                    case METHOD -> methods.add(el);
                }
            }
        }

        Map<Name, Set<Element>> methodMap = new LinkedHashMap<>();
        for (Element m : methods) {
            methodMap.computeIfAbsent(m.getSimpleName(), k -> new HashSet<>()).add(m);
        }

        // remove unnecessary object method overrides
        // mainly toString(): string;
        outer:
        for (Map.Entry<Name, Set<Element>> ent : methodMap.entrySet()) {
            if (!objectMethodNames.contains(ent.getKey())) continue;
            for (Element m : ent.getValue()) if (!isObjectMethod(m)) continue outer;
            methods.removeAll(ent.getValue());
        }

        StringBuilder fieldDeclarations = new StringBuilder();
        for (Element field : fields) {
            if (shouldIgnore(field)) continue;
            var collisions = methods.stream().filter(method -> !shouldIgnore(method)
                    && method.getSimpleName().equals(field.getSimpleName())).toList();
            String declaration = genField(field);
            // Graal reads the field but invokes the method when both share a name.
            if (!collisions.isEmpty()) {
                String fieldName = field.getSimpleName().toString();
                int nameStart = declaration.lastIndexOf(fieldName + ": ");
                int typeStart = nameStart + fieldName.length() + 2;
                String fieldType = declaration.substring(typeStart, declaration.length() - 1);
                boolean writable = !field.getModifiers().contains(Modifier.FINAL);
                fieldDeclarations.append(declaration, 0, writable ? nameStart : typeStart);
                if (writable) fieldDeclarations.append("get ").append(fieldName).append("(): ");
                fieldDeclarations.append("(").append(fieldType).append(") & {\n");
                for (Element method : collisions) {
                    fieldDeclarations.append(StringHelpers.tabIn(genMethod((ExecutableElement) method)
                            .replaceFirst("(?m)^" + Pattern.quote(fieldName) + "(?=[<(])", ""))).append("\n");
                }
                fieldDeclarations.append("};\n");
                if (writable) fieldDeclarations.append("set ").append(fieldName).append("(value: ").append(fieldType).append(");\n");
                methods.removeAll(collisions);
            } else {
                fieldDeclarations.append(declaration).append("\n");
            }
        }
        StringBuilder s = new StringBuilder("interface ").append(name);
        if (!type.getTypeParameters().isEmpty()) {
            s.append("<");
            for (var parameter : type.getTypeParameters()) {
                s.append(parameter.getSimpleName()).append(" = unknown, ");
            }
            s.setLength(s.length() - 2);
            s.append(">");
        }
        s.append(" extends BaseEvent");
        if (cancellable) s.append(", Cancellable");
        s.append(" {\n").append(StringHelpers.tabIn(fieldDeclarations.toString()));
        String m = genMethods(methods);
        if (!m.isEmpty()) s.append("\n").append(StringHelpers.tabIn(m)).append("\n");
        s.append("}");

        return s.toString().replaceAll("\\{[\n ]+\\}", "{}").replaceAll("\n\n\n+", "\n\n");
    }

}
