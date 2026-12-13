package xyz.wagyourtail.doclet.tsdoclet.parsers;

import com.sun.source.doctree.*;
import org.jetbrains.annotations.NotNull;
import xyz.wagyourtail.StringHelpers;
import xyz.wagyourtail.doclet.*;
import xyz.wagyourtail.doclet.tsdoclet.Main;
import xyz.wagyourtail.doclet.tsdoclet.PackageTree;

import javax.lang.model.element.*;
import javax.lang.model.type.*;
import java.util.*;
import java.util.stream.Collectors;

import static xyz.wagyourtail.doclet.tsdoclet.PackageTree.tsReservedWords;

public abstract class AbstractParser {
    static final public Set<String> javaAliases = Set.of(
        "java.lang.Array",
        "java.lang.Class",
        "java.util.Collection",
        "java.util.List",
        "java.util.Map",
        "java.util.Set"
    );
    static final public Map<String, String> javaNumberType = Map.of(
        "java.lang.Integer",   "int",
        "java.lang.Float",     "float",
        "java.lang.Long",      "long",
        "java.lang.Short",     "short",
        "java.lang.Character", "char",
        "java.lang.Byte",      "byte",
        "java.lang.Double",    "double",
        "java.lang.Number",    "number"
    );
    static final public Map<String, String> functionalInterfaces = Map.ofEntries(
        Map.entry("java.util.function.Consumer",       "JavaConsumer<$0>"),
        Map.entry("java.util.function.BiConsumer",     "JavaBiConsumer<$0, $1>"),
        Map.entry("java.util.function.Function",       "JavaFunction<$0, $1>"),
        Map.entry("java.util.function.BiFunction",     "JavaBiFunction<$0, $1, $2>"),
        Map.entry("java.util.function.Predicate",      "JavaPredicate<$0>"),
        Map.entry("java.util.function.BiPredicate",    "JavaBiPredicate<$0, $1>"),
        Map.entry("java.util.function.Supplier",       "JavaSupplier<$0>"),
        Map.entry("java.util.function.UnaryOperator",  "JavaUnaryOperator<$0>"),
        Map.entry("java.util.function.BinaryOperator", "JavaBinaryOperator<$0>"),
        Map.entry("java.util.function.IntFunction",    "JavaIntFunction<$0>"),
        Map.entry("java.util.Comparator",              "JavaComparator<$0>"),
        Map.entry("java.lang.Runnable",                "JavaRunnable")
    );
    // Graal can only call plain JS functions on the script's thread: synchronous collection calls and sequential stream pipelines.
    static final private Map<String, Set<String>> synchronousCallbacks = Map.of(
        "java.lang.Iterable",      Set.of("forEach"),
        "java.util.Iterator",      Set.of("forEachRemaining"),
        "java.util.Spliterator",   Set.of("forEachRemaining", "tryAdvance"),
        "java.util.Collection",    Set.of("removeIf", "toArray"),
        "java.util.List",          Set.of("replaceAll", "sort"),
        "java.util.Map",           Set.of("forEach", "compute", "computeIfAbsent", "computeIfPresent", "merge", "replaceAll"),
        "java.util.Optional",      Set.of("ifPresent", "ifPresentOrElse", "filter", "map", "flatMap", "or", "orElseGet", "orElseThrow"),
        "java.util.stream.Stream", Set.of("filter", "map", "flatMap", "mapMulti", "peek", "takeWhile", "dropWhile", "forEach",
                "forEachOrdered", "toArray", "reduce", "collect", "sorted", "min", "max", "anyMatch", "allMatch", "noneMatch")
    );

    private static final Set<String> loggedTypes = new HashSet<>();
    private final String path;
    protected final TypeElement type;
    public boolean isPackage = true;
    private transient boolean returnsSelf = false;
    private transient boolean rawCallbacks = false;
    private transient List<String> callbackArguments = null;

    public static TypeElement objectElement;
    public static Set<ExecutableElement> objectMethods;
    public static Set<Name> objectMethodNames;

    public static void initObjectElement() {
        objectElement = Main.elementUtils.getTypeElement("java.lang.Object");
        objectMethods = objectElement.getEnclosedElements().stream()
                .filter(e -> e.getKind() == ElementKind.METHOD && checkModifier(e, false))
                .map(e -> (ExecutableElement) e)
                .collect(Collectors.toUnmodifiableSet());
        objectMethodNames = objectMethods.stream()
                .map(ExecutableElement::getSimpleName)
                .collect(Collectors.toUnmodifiableSet());
    }

    public AbstractParser(TypeElement type) {
        this.type = type;
        Element elem = type.getEnclosingElement();
        while (!(elem instanceof PackageElement)) elem = elem.getEnclosingElement();
        this.path = ((PackageElement) elem).getQualifiedName().toString();
    }

    public String genFields(Set<Element> fields) {
        final StringBuilder s = new StringBuilder();
        for (Element field : fields) {
            if (checkModifier(field, false) && !shouldIgnore(field)) {
                s.append(genField(field)).append("\n");
            }
        }
        return s.toString();
    }

    public String genStaticFields(Set<Element> fields) {
        final StringBuilder s = new StringBuilder();
        for (Element field : fields) {
            if (checkModifier(field, true) && !shouldIgnore(field)) {
                s.append(genField(field)).append("\n");
            }
        }
        return s.toString();
    }

    public String genMethods(Set<Element> methods) {
        final StringBuilder s = new StringBuilder();
        for (Element method : methods) {
            if (checkModifier(method, false) && !shouldIgnore(method)) {
                s.append(genMethod((ExecutableElement) method)).append("\n");
            }
        }
        return s.toString();
    }

    public String genStaticMethods(Set<Element> methods) {
        final StringBuilder s = new StringBuilder();
        for (Element method : methods) {
            if (checkModifier(method, true) && !shouldIgnore(method)) {
                s.append(genMethod((ExecutableElement) method)).append("\n");
            }
        }
        return s.toString();
    }

    public String genConstructors(Set<Element> methods) {
        final StringBuilder s = new StringBuilder();
        for (Element method : methods) {
            if (!method.getModifiers().contains(Modifier.PUBLIC)) continue;
            if (shouldIgnore(method)) continue;
            s.append(genConstructor((ExecutableElement) method)).append("\n");
        }
        return s.toString();
    }

    public String genField(Element field) {
        StringBuilder s = new StringBuilder();
        s.append(genComment(field));

        // modifiers
        Set<Modifier> mods = field.getModifiers();
        if (mods.contains(Modifier.STATIC)) s.append("static ");
        if (mods.contains(Modifier.FINAL)) s.append("readonly ");

        // name
        s.append(field.getSimpleName()).append(": ");

        // type
        DocletReplaceReturn replace = field.getAnnotation(DocletReplaceReturn.class);
        if (replace != null) {
            s.append(replace.value());
        } else {
            s.append(transformType(field));
            if (isNullable(field)) s.append(" | null");
        }

        s.append(";");

        return s.toString();
    }

    public String genMethod(ExecutableElement method) {
        return genExecutable(method, false);
    }

    public String genConstructor(ExecutableElement constructor) {
        return genExecutable(constructor, true);
    }

    public String genExecutable(ExecutableElement e, boolean isConstructor) {
        MapContract contract = isConstructor ? null : mapContract(e);
        if (contract == null && !isConstructor && isOptionalOrElse(e)) {
            return genExecutable(e, false, null) + "\n" + genExecutable(e, false, new MapContract(true, Map.of(), Set.of(), null, Set.of(0)));
        }
        if (contract != null && contract.nonNullOverload() != null) {
            return genExecutable(e, false, contract.nonNullOverload()) + "\n" + genExecutable(e, false, contract);
        }
        return genExecutable(e, isConstructor, contract);
    }

    private String genExecutable(ExecutableElement e, boolean isConstructor, MapContract contract) {
        final StringBuilder s = new StringBuilder();
        s.append(genComment(e));
        boolean synchronous = !isConstructor && allowsRawCallbacks(e);
        ExecutableType executableType = (ExecutableType) e.asType();
        if (!isConstructor && !e.getModifiers().contains(Modifier.STATIC)
                && Main.typeUtils.isSubtype(Main.typeUtils.erasure(type.asType()),
                        Main.typeUtils.erasure(e.getEnclosingElement().asType()))) {
            executableType = (ExecutableType) Main.typeUtils.asMemberOf((DeclaredType) type.asType(), e);
        }
        if (!isConstructor && e.getModifiers().contains(Modifier.STATIC)) s.append("static ");

        // name
        s.append(isConstructor ? "constructor " : e.getSimpleName());

        // type params
        DocletReplaceTypeParams replace = e.getAnnotation(DocletReplaceTypeParams.class);
        if (replace != null) {
            if (!replace.value().isEmpty()) s.append("<").append(replace.value()).append(">");
        } else if (!isConstructor) {
            List<? extends TypeParameterElement> typeParams = e.getTypeParameters();
            if (!typeParams.isEmpty()) {
                s.append("<");
                for (int i = 0; i < typeParams.size(); i++) {
                    TypeParameterElement param = typeParams.get(i);
                    s.append(transformType(param));
                    String ext = transformType(executableType.getTypeVariables().get(i).getUpperBound());
                    if (!ext.equals("any")) {
                        s.append(" extends ").append(ext);
                    }
                    s.append(", ");
                }
                s.setLength(s.length() - ", ".length());
                s.append(">");
            }
        }

        // params
        s.append("(");
        DocletReplaceParams replace2 = e.getAnnotation(DocletReplaceParams.class);
        if (replace2 != null) {
            s.append(replace2.value());
        } else {
            List<? extends VariableElement> params = e.getParameters();
            if (!params.isEmpty()) {
                VariableElement restParam = e.isVarArgs() ? params.get(params.size() - 1) : null;
                for (int i = 0; i < params.size(); i++) {
                    VariableElement param = params.get(i);
                    TypeMirror parameterType = executableType.getParameterTypes().get(i);
                    String name = param.getSimpleName().toString();
                    if (restParam == param) {
                        s.append("...");
                        if (tsReservedWords.contains(name)) s.append("_");
                        s.append(name).append(": ").append("JavaVarArgs<").append(transformType(parameterType, true));
                        int sl2 = s.length() - "[]".length();
                        if (s.substring(sl2).equals("[]")) s.setLength(sl2);
                        else System.out.println("varargs type is not array?? " + type.getSimpleName() + "." + e.getSimpleName());
                        if (isNullable(param)) s.append(" | null");
                        s.append(">");
                    } else {
                        if (tsReservedWords.contains(name)) s.append("_");
                        rawCallbacks = synchronous;
                        callbackArguments = contract == null ? null : contract.callbacks().get(i);
                        String parameter = transformType(parameterType, true);
                        rawCallbacks = false;
                        callbackArguments = null;
                        if (contract != null && contract.nonNullParameters().contains(i)) parameter = "NonNullable<" + parameter + ">";
                        s.append(name).append(": ").append(parameter);
                        if (isNullable(param) || contract != null && contract.nullableParameters().contains(i)) s.append(" | null");
                    }
                    s.append(", ");
                }
                s.setLength(s.length() - ", ".length());
            }
        }
        s.append(")");

        // return type
        if (!isConstructor) {
            s.append(": ");
            DocletReplaceReturn replace3 = e.getAnnotation(DocletReplaceReturn.class);
            if (replace3 != null) {
                transformType(e.getReturnType()); // to add type to the Packages
                s.append(replace3.value());
            } else if (returnsSelf && type.asType().equals(e.getReturnType())) {
                s.append("this");
            } else {
                if (isCollectionArrayGenerator(e)) {
                    s.append("JavaArray<").append(transformType(((ArrayType) executableType.getReturnType()).getComponentType())).append(" | null>");
                } else {
                    s.append(transformType(executableType.getReturnType()));
                }
                if (isNullable(e) || contract != null && contract.nullableReturn()) s.append(" | null");
            }
        }

        s.append(";");

        return s.toString();
    }

    private boolean isCollectionArrayGenerator(ExecutableElement e) {
        return !e.getModifiers().contains(Modifier.STATIC) && e.getSimpleName().contentEquals("toArray")
                && e.getReturnType().getKind() == TypeKind.ARRAY && e.getParameters().size() == 1
                && e.getParameters().get(0).asType() instanceof DeclaredType parameter
                && parameter.asElement() instanceof TypeElement parameterType
                && parameterType.getQualifiedName().contentEquals("java.util.function.IntFunction")
                && isSubtypeOf("java.util.Collection");
    }

    private boolean allowsRawCallbacks(ExecutableElement e) {
        if (e.getModifiers().contains(Modifier.STATIC)) return false;
        if (!path.equals("java.util") && !path.equals("java.util.stream")) return false;
        return synchronousCallbacks.entrySet().stream().anyMatch(entry -> entry.getValue().contains(e.getSimpleName().toString())
                && isSubtypeOf(entry.getKey()));
    }

    private boolean isSubtypeOf(String qualifiedName) {
        TypeElement owner = Main.elementUtils.getTypeElement(qualifiedName);
        return owner != null && Main.typeUtils.isSubtype(Main.typeUtils.erasure(type.asType()), Main.typeUtils.erasure(owner.asType()));
    }

    private record MapContract(boolean nullableReturn, Map<Integer, List<String>> callbacks, Set<Integer> nonNullParameters,
                               MapContract nonNullOverload, Set<Integer> nullableParameters) {
        MapContract(boolean nullableReturn, Map<Integer, List<String>> callbacks, Set<Integer> nonNullParameters, MapContract nonNullOverload) {
            this(nullableReturn, callbacks, nonNullParameters, nonNullOverload, Set.of());
        }
    }

    private boolean isOptionalOrElse(ExecutableElement e) {
        return type.getQualifiedName().contentEquals("java.util.Optional") && e.getSimpleName().contentEquals("orElse")
                && e.getParameters().size() == 1;
    }

    private MapContract mapContract(ExecutableElement e) {
        if (e.getModifiers().contains(Modifier.STATIC) || !path.startsWith("java.util") || !isSubtypeOf("java.util.Map")) return null;
        TypeKind returnKind = e.getReturnType().getKind();
        if (returnKind != TypeKind.TYPEVAR && returnKind != TypeKind.DECLARED) return null;
        return switch (e.getSimpleName() + "/" + e.getParameters().size()) {
            case "get/1", "put/2", "remove/1", "putIfAbsent/2", "replace/2" -> new MapContract(true, Map.of(), Set.of(), null);
            case "compute/2" -> new MapContract(true, Map.of(1, List.of("%s", "%s | null", "%s | null")), Set.of(), null);
            case "computeIfAbsent/2" -> new MapContract(true, Map.of(1, List.of("%s", "%s | null")), Set.of(),
                    new MapContract(false, Map.of(1, List.of("%s", "NonNullable<%s>")), Set.of(), null));
            case "computeIfPresent/2" -> new MapContract(true, Map.of(1, List.of("%s", "NonNullable<%s>", "%s | null")), Set.of(), null);
            case "merge/3" -> new MapContract(true, Map.of(2, List.of("NonNullable<%s>", "NonNullable<%s>", "%s | null")), Set.of(1), null);
            default -> null;
        };
    }

    public String transformType(Element elem) {
        return transformType(elem.asType(), false, false);
    }

    public String transformType(Element elem, boolean isParamType) {
        return transformType(elem.asType(), isParamType, false);
    }

    @SuppressWarnings("unused")
    public String transformType(Element elem, boolean isParamType, boolean isExtends) {
        return transformType(elem.asType(), isParamType, isExtends);
    }

    public String transformType(TypeMirror type) {
        return transformType(type, false, false);
    }

    @SuppressWarnings("unused")
    public String transformType(TypeMirror type, boolean isParamType) {
        return transformType(type, isParamType, false);
    }

    public String transformType(TypeMirror type, boolean isParamType, boolean isExtends) {
        return transformType(type, isParamType, isExtends, false);
    }

    private String transformType(TypeMirror type, boolean isParamType, boolean isExtends, boolean nativeFunctionalTypes) {
        switch (type.getKind()) {
            case BOOLEAN -> {
                return "boolean";
            }
            case BYTE -> {
                return isParamType ? "byte" : "number";
            }
            case SHORT -> {
                return isParamType ? "short" : "number";
            }
            case INT -> {
                return isParamType ? "int" : "number";
            }
            case LONG -> {
                return isParamType ? "long" : "number";
            }
            case FLOAT -> {
                return isParamType ? "float" : "number";
            }
            case DOUBLE -> {
                return isParamType ? "double" : "number";
            }
            case CHAR -> {
                return isParamType ? "char" : "number";
            }
            case VOID, NONE -> {
                return "void";
            }
            case DECLARED -> {
                boolean synchronousCallback = rawCallbacks;
                List<String> formats = callbackArguments;
                rawCallbacks = false;
                callbackArguments = null;
                final Element typeElement = ((DeclaredType) type).asElement();
                StringBuilder rawType = new StringBuilder(typeElement.getSimpleName().toString());
                Element enclosing = typeElement.getEnclosingElement();
                // full class name
                while (enclosing instanceof TypeElement) {
                    rawType.insert(0, enclosing.getSimpleName().toString() + "$");
                    enclosing = enclosing.getEnclosingElement();
                }

                String classpath = ((QualifiedNameable) enclosing).getQualifiedName().toString();
                // check Event and Library type (probably none Library)
                if (classpath.startsWith("xyz.wagyourtail.")) {
                    Optional<String> special = typeElement.getAnnotationMirrors().stream()
                            .map(a -> switch (a.getAnnotationType().asElement().getSimpleName().toString()) {
                                case "Event" -> "Events." + Main.getAnnotationValue(a);
                                case "Library" -> "typeof " + Main.getAnnotationValue(a);
                                default -> null;
                            })
                            .filter(Objects::nonNull)
                            .findFirst();
                    if (special.isPresent()) return special.get();
                }

                // detect types defined in Graal.d.ts
                boolean aliased = false;
                if (!isExtends && javaAliases.contains(classpath + "." + rawType)) {
                    aliased = true;
                    rawType.insert(0, "Java");
                    if (isParamType && rawType.toString().equals("JavaClass")) rawType.append("Arg");
                } else rawType.insert(0, classpath + ".");

                // type params
                List<? extends TypeMirror> params = ((DeclaredType) type).getTypeArguments();
                if (isParamType && !nativeFunctionalTypes && functionalInterfaces.containsKey(rawType.toString())) {
                    String res = functionalInterfaces.get(rawType.toString());
                    if (synchronousCallback) res = res.replaceFirst("^Java", "JavaSync");
                    int size = ((TypeElement) typeElement).getTypeParameters().size();
                    for (int i = 0; i < size; i++) {
                        String argument = "any";
                        if (!params.isEmpty()) {
                            TypeMirror param = params.get(i);
                            if (param.getKind() == TypeKind.WILDCARD) {
                                TypeMirror bound = ((WildcardType) param).getExtendsBound();
                                if (bound == null) bound = ((WildcardType) param).getSuperBound();
                                if (bound != null) param = bound;
                            }
                            // Java receives callback results through erased generics, so it needs real Java arrays.
                            argument = transformType(param, param.getKind() != TypeKind.ARRAY, false, true);
                        }
                        if (formats != null) argument = formats.get(i).replace("%s", argument);
                        res = res.replace("$" + i, argument);
                    }
                    return res;
                }

                if (!params.isEmpty()) {
                    rawType.append("<");
                    for (TypeMirror param : params) {
                        rawType.append(transformType(param, isParamType, false, nativeFunctionalTypes)).append(", ");
                    }
                    rawType.setLength(rawType.length() - 2);
                    rawType.append(">");
                } else if (typeElement instanceof TypeElement declared && !declared.getTypeParameters().isEmpty()) {
                    rawType.append("<").append(String.join(", ", Collections.nCopies(declared.getTypeParameters().size(), "any"))).append(">");
                }

                String res = rawType.toString();

                // Raw Minecraft and JOML classes are outside the generated API surface.
                if (res.startsWith("net.minecraft.") || res.startsWith("org.joml.")) {
                    return "/* " + res.replaceAll("/\\* ", "").replaceAll(" \\*/(?: any)?", "") + " */ any";
                }

                // check BaseEvent
                if (res.equals("xyz.wagyourtail.jsmacros.core.event.BaseEvent")) {
                    return "Events.BaseEvent";
                }

                // register this type to the package tree for further type generation
                Main.classes.addClass(((DeclaredType) type).asElement());

                // primitive/aliased check
                if (!isExtends && res.startsWith("java.lang")) {
                    if (javaNumberType.containsKey(res)) {
                        return isParamType ? javaNumberType.get(res) : "number";
                    }

                    switch (res) {
                        case "java.lang.Boolean" -> { return "boolean"; }
                        case "java.lang.String"  -> { return "string";  }
                        case "java.lang.Object"  -> { return "any";     }
                    }
                } else {
                    if (aliased) return res;
                }

                // insert root name to be able to actually reference this type
                // if it's redundant, the regex in PackageTree#genTSTree() will take care of it
                if (!isPackage || !res.startsWith(this.path + ".")) return "Packages." + res;
                // at this point, res must be starts with this.path, because of the condition above

                String withoutTypeParams = res.contains("<") ? res.substring(0, res.indexOf("<")) : res;

                // if res isn't in the same package as this.type
                if (withoutTypeParams.substring(this.path.length() + 1).contains(".")) return "Packages." + res;
                // if res is defined in Graal.d.ts, don't trim the path (as the next line did)
                // because otherwise this won't be able to reference it
                if (PackageTree.predefinedClasses.contains(withoutTypeParams)) return res;
                // trim the path
                return res.substring(this.path.length() + 1);
            }
            case TYPEVAR -> {
                return ((TypeVariable) type).asElement().getSimpleName().toString();
            }
            case ARRAY -> {
                String component = transformType(((ArrayType) type).getComponentType(), isParamType, isExtends, nativeFunctionalTypes);
                return isParamType ? component + "[]" : "JavaArray<" + component + ">";
            }
            case WILDCARD -> {
                TypeMirror bound = ((WildcardType) type).getExtendsBound();
                if (bound == null) bound = ((WildcardType) type).getSuperBound();
                return bound == null ? "any" : transformType(bound, isParamType, isExtends, nativeFunctionalTypes);
            }
            case INTERSECTION -> {
                StringBuilder s = new StringBuilder("(");
                for (TypeMirror t : ((IntersectionType) type).getBounds()) {
                    s.append(transformType(t, isParamType, isExtends, nativeFunctionalTypes)).append(" & ");
                }
                s.setLength(s.length() - " & ".length());
                s.append(")");
                return s.toString();
            }
            case UNION -> {
                StringBuilder s = new StringBuilder("(");
                for (TypeMirror t : ((UnionType) type).getAlternatives()) {
                    s.append(transformType(t, isParamType, isExtends, nativeFunctionalTypes)).append(" | ");
                }
                s.setLength(s.length() - " | ".length());
                s.append(")");
                return s.toString();
            }
        }
        throw new UnsupportedOperationException(String.valueOf(type.getKind()));
    }

    public String genComment(Element element) {
        checkEnumType(element);
        returnsSelf = false;

        DocCommentTree tree = Main.treeUtils.getDocCommentTree(element);
        boolean isDeprecated = Main.elementUtils.isDeprecated(element);
        if (tree == null) return isDeprecated ? "/** @deprecated */\n" : "";

        StringBuilder b = new StringBuilder();
        b.append(genCommentDesc(tree.getFullBody()).replaceAll("(?<=[.,:;>]) ?\n", "  \n"));

        for (DocTree blockTag : tree.getBlockTags()) {
            switch (blockTag.getKind()) {
                case SEE -> {
                    for (DocTree see : ((SeeTree) blockTag).getReference()) {
                        b.append("\n@see ");
                        if (see.getKind() == DocTree.Kind.REFERENCE) {
                            b.append(convertSignature(((ReferenceTree) see).getSignature()));
                        } else {
                            b.append(see);
                        }
                    }
                }
                case PARAM -> {
                    ParamTree param = (ParamTree) blockTag;
                    List<? extends DocTree> description = param.getDescription();
                    if (!description.isEmpty()) {
                        b.append(param.isTypeParameter() ? "\n@template " : "\n@param ")
                                .append(param.getName().getName()).append(" ")
                                .append(genCommentDesc(description));
                    }
                }
                case RETURN -> {
                    List<? extends DocTree> description = ((ReturnTree) blockTag).getDescription();
                    if (!description.isEmpty()) {
                        String desc = genCommentDesc(description);
                        if (desc.startsWith("self") && (desc.length() == "self".length() || desc.charAt("self".length()) == ' ')) returnsSelf = true;
                        b.append("\n@return ");
                        // to prevent vscode from parsing the description as type
                        // typescript already provided the type, so assign it as any is fine
                        if (desc.startsWith("{")) b.append("{*} ");
                        b.append(desc);
                    }
                }
                case SINCE -> b.append("\n@since ").append(genCommentDesc(((SinceTree) blockTag).getBody()));
                case DEPRECATED -> b.append("\n@deprecated ").append(genCommentDesc(((DeprecatedTree) blockTag).getBody()));
                default -> b.append("\n").append(blockTag);
            }
        }

        String fin = b.toString().trim()
            .replaceAll("\n <p>", "\n")
            .replaceAll("</?pre>", "```")
            // is there any better way to parse html tag?
            .replaceAll("<a (?:\n|.)*?href=\"([^\"]*)\"(?:\n|.)*?>((?:\n|.)*?)</a>", "[$2]($1)")
            .replaceAll("&lt;", "<")
            .replaceAll("&gt;", ">");
        if (fin.isBlank()) return isDeprecated ? "/** @deprecated */\n" : "";

        if (isDeprecated && !b.toString().contains("@deprecated")) {
            fin += "\n@deprecated";
        }

        if (fin.startsWith("@since") && !fin.contains("\n")) return "/** " + fin + " */\n";

        return ("\n/**\n" +
            StringHelpers.addToLineStarts(fin, " * ") +
            "\n */\n").replaceAll("\n \\* +\n", "\n *\n");
    }

    private String genCommentDesc(List<? extends DocTree> desc) {
        final StringBuilder s = new StringBuilder();
        for (DocTree docTree : desc) {
            switch (docTree.getKind()) {
                case LINK, LINK_PLAIN -> {
                    String sig = ((LinkTree) docTree).getReference().getSignature();
                    if (javaNumberType.containsKey(sig)) s.append(javaNumberType.get(sig));
                    else if (sig.equals("java.lang.String")) s.append("string");
                    else if (sig.equals("java.lang.Boolean")) s.append("boolean");
                    else {
                        String str = convertSignature(sig);
                        int i = str.indexOf("<");
                        if (i == -1) i = str.indexOf("(");
                        s.append("{@link ");
                        if (i == -1) {
                            s.append(str).append("}");
                        } else {
                            s.append(str, 0, i).append("}").append(str.substring(i));
                        }
                    }
                }
                case CODE -> s.append("`").append(((LiteralTree) docTree).getBody()).append("`");
                default -> s.append(docTree);
            }
        }
        return s.toString();
    }

    private String convertSignature(String sig) {
        if (sig.matches("^xyz\\.wagyourtail\\.[^#]+\\w$")) return sig.replaceFirst("^.+\\.(?=[^.]+$)", "");
        if (sig.matches("^\\w+\\.(?:\\w+\\.)+[\\w$_]+$")) return "Packages." + sig;
//        sig = sig.replaceFirst("(?<=\\S)(?=[<(])", " ");
        return sig.startsWith("#")
            ? sig.substring(1)
            : sig.replaceFirst("^(?:xyz\\.wagyourtail\\.jsmacros\\.(?:client\\.api|core)\\.library\\.impl\\.)?F([A-Z]\\w+)#", "$1.").replaceFirst("#", ".");
    }

    public abstract String genTSInterface();

    public String getQualifiedType() {
        return isPackage ? this.path + "." + transformType(type) : transformType(type);
    }

    public static void checkEnumType(Element element) {
        DocletDeclareType enumType = element.getAnnotation(DocletDeclareType.class);
        if (enumType == null) return;

        if (Main.enumTypes.containsKey(enumType.name())
                && !loggedTypes.contains(enumType.name())
                && !Objects.equals(Main.enumTypes.get(enumType.name()), enumType.type())
        ) {
            System.out.println("Duplicate enum type name: " + enumType.name());
            loggedTypes.add(enumType.name());
        }
        Main.enumTypes.put(enumType.name(), enumType.type());
    }

    public static boolean checkModifier(@NotNull Element e, boolean shouldBeStatic) {
        Set<Modifier> mods = e.getModifiers();
        return mods.contains(Modifier.PUBLIC) && mods.contains(Modifier.STATIC) == shouldBeStatic;
    }

    public static boolean shouldIgnore(@NotNull Element e) {
        return e.getAnnotation(DocletIgnore.class) != null;
    }

    @SuppressWarnings("BooleanMethodIsAlwaysInverted")
    protected boolean isObjectMethod(Element m) {
        if (!objectMethodNames.contains(m.getSimpleName())
        ||  m.getKind() != ElementKind.METHOD
        ||  Main.treeUtils.getDocCommentTree(m) != null) return false;
        for (ExecutableElement om : objectMethods) {
            if (Main.elementUtils.overrides((ExecutableElement) m, om, type)) return true;
        }
        return false;
    }

    public boolean isNullable(Element e) {
        return e.getAnnotationMirrors().stream()
                .anyMatch(a -> a.getAnnotationType().asElement().getSimpleName().contentEquals("Nullable"));
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof AbstractParser that)) return false;
        return type.equals(that.type);
    }

    @Override
    public int hashCode() {
        return Objects.hash(type);
    }

}
