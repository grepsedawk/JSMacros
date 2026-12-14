// SPDX-License-Identifier: MIT

namespace TypeScriptRegression {
    type Assert<T extends true> = T;
    type Equal<A, B> = (<T>() => T extends A ? 1 : 2) extends (<T>() => T extends B ? 1 : 2) ? true : false;
    type NotAny<T> = 0 extends (1 & T) ? false : true;

    // @ts-expect-error Inline scripts have no file.
    file.getName();
    if (file !== null) {
        const scriptFile: Packages.java.io.File = file;
    }
    const scriptContext: EventContainer = context;
    // @ts-expect-error A script started without an event has a null event.
    event.getEventName();
    if (event !== null) {
        const eventName: string = event.getEventName();
    }
    type GlobalEvent = Assert<Equal<typeof event, Events.BaseEvent | null>>;
    const packetBuffer = Client.createPacketByteBuffer();
    const packetNames = packetBuffer.getPacketNames();
    type PacketNames = Assert<Equal<typeof packetNames, JavaList<PacketName>>>;
    type KnownPacket = Assert<Equal<Extract<PacketName, "ClientboundEntityPositionSyncPacket">, "ClientboundEntityPositionSyncPacket">>;
    packetBuffer.toPacket("CustomModPacket");

    type GlobalContext = Assert<NotAny<typeof context>>;
    type NonNullContext = Assert<Equal<Extract<typeof context, null>, never>>;
    type GlobalFile = Assert<Equal<typeof file, Packages.java.io.File | null>>;
    // @ts-expect-error Events must be narrowed before using their payload.
    event.message;
    JsMacros.assertEvent(event, "SendMessage");
    type NarrowedEvent = Assert<Equal<typeof event, Events.SendMessage>>;
    const message: string | null = event.message;
    // @ts-expect-error SendMessage.message is nullable.
    const unsafeMessage: string = event.message;
    event.message = "hello";
    event.cancel();

    JsMacros.on("RecvMessage", JavaWrapper.methodToJava((received, listenerContext) => {
        type CallbackEvent = Assert<Equal<typeof received, Events.RecvMessage>>;
        type CallbackContext = Assert<Equal<typeof listenerContext, EventContainer>>;
        const text: TextHelper | null = received.text;
        // @ts-expect-error The text can be null.
        received.text.getString();
        if (received.text !== null) {
            const content: string = received.text.getString();
        }
        received.cancel();
        listenerContext.releaseLock();
        // @ts-expect-error This event has no key field.
        received.key;
    }));
    JsMacros.once("Tick", JavaWrapper.methodToJava(tick => {
        type CallbackEvent = Assert<Equal<typeof tick, Events.Tick>>;
        // @ts-expect-error Tick is not cancellable.
        tick.cancel();
    }));
    // @ts-expect-error Event names are checked.
    JsMacros.on("NotAnEvent", JavaWrapper.methodToJava(() => {}));
    // @ts-expect-error Actual MethodWrapper parameters still require JavaWrapper conversion.
    JsMacros.on("Tick", () => {});
    const waited = JsMacros.waitForEvent("SendMessage");
    type WaitedEvent = Assert<Equal<typeof waited.event, Events.SendMessage>>;
    type WaitedContext = Assert<NotAny<typeof waited.context>>;
    const wrappedEvent = null as unknown as Events.WrappedScript<number, string, boolean>;
    type WrappedArgument = Assert<Equal<typeof wrappedEvent.arg1, number | null>>;
    type WrappedSecondArgument = Assert<Equal<typeof wrappedEvent.arg2, string | null>>;
    type WrappedResult = Assert<Equal<typeof wrappedEvent.result, boolean | null>>;
    // @ts-expect-error The wrapped script has not necessarily set a result yet.
    wrappedEvent.result.valueOf();
    if (wrappedEvent.result !== null) wrappedEvent.result.valueOf();
    function checkInferredWrappedScript(wrapped: Events.BaseEvent | null) {
        JsMacros.assertEvent(wrapped, "WrappedScript");
        type InferredWrappedScript = Assert<Equal<typeof wrapped, Events.WrappedScript<unknown, unknown, unknown>>>;
        type InferredWrappedArgument = Assert<Equal<typeof wrapped.arg1, unknown>>;
        type InferredWrappedSecondArgument = Assert<Equal<typeof wrapped.arg2, unknown>>;
        type InferredWrappedResult = Assert<Equal<typeof wrapped.result, unknown>>;
        // @ts-expect-error Wrapped script payloads need explicit types or runtime narrowing.
        wrapped.arg1.toUpperCase();
        // @ts-expect-error Wrapped script results have no inferred payload type.
        wrapped.result.valueOf();
    }
    const customEvent = null as unknown as Events.Custom;
    const joinable: boolean = customEvent.joinable();
    const joinableField: boolean = customEvent.joinable;
    customEvent.joinable = true;
    // @ts-expect-error Custom.joinable stores a boolean.
    customEvent.joinable = "yes";
    const canceled: boolean = event.isCanceled();

    Client.pingAsync("localhost", JavaWrapper.methodToJava((server, error) => {
        type PingResult = Assert<NotAny<typeof server>>;
        type PingError = Assert<NotAny<typeof error>>;
        if (error !== null) {
            const errorMessage: string = error.getMessage();
        }
    }));

    const player = Player.getPlayer();
    type PlayerResult = Assert<NotAny<typeof player>>;
    type NullablePlayer = Assert<Equal<Extract<typeof player, null>, null>>;
    // @ts-expect-error The player is absent outside a world.
    player.getX();
    if (player !== null) {
        const x = player.getX();
        type PlayerCoordinate = Assert<Equal<typeof x, number>>;
        // @ts-expect-error Numeric coordinates are not strings.
        const invalid: string = x;
    }
    function unwrap<T>(helper: BaseHelper<T>): T {
        const raw = helper.getRaw();
        return raw;
    }
    const genericHelper = null as unknown as BaseHelper<{ readonly value: number }>;
    const raw = unwrap(genericHelper);
    type GenericHelper = Assert<Equal<typeof raw, { readonly value: number }>>;
    // @ts-expect-error Helper type arguments must survive unwrapping.
    const invalidHelper: string = raw;

    const JavaFile = Java.type("java.io.File");
    type KnownJavaClass = Assert<Equal<typeof JavaFile, typeof Packages.java.io.File>>;
    const javaFile = new JavaFile("example.txt");
    type JavaInstance = Assert<Equal<typeof javaFile, Packages.java.io.File>>;
    const filteredNames = javaFile.list((directory, name) => name.endsWith(".txt"));
    type FilteredNames = Assert<Equal<typeof filteredNames, JavaArray<string> | null>>;
    const directoryFilter = null as unknown as Packages.java.io.FileFilter;
    const nameFilter = null as unknown as Packages.java.io.FilenameFilter;
    const listedNames = javaFile.list();
    type ListedNames = Assert<Equal<typeof listedNames, JavaArray<string> | null>>;
    const listedFiles = javaFile.listFiles();
    type ListedFiles = Assert<Equal<typeof listedFiles, JavaArray<Packages.java.io.File> | null>>;
    const filteredFiles = javaFile.listFiles(directoryFilter);
    type FilteredFiles = Assert<Equal<typeof filteredFiles, JavaArray<Packages.java.io.File> | null>>;
    const nameFilteredFiles = javaFile.listFiles(nameFilter);
    type NameFilteredFiles = Assert<Equal<typeof nameFilteredFiles, JavaArray<Packages.java.io.File> | null>>;
    const nameFilteredNames = javaFile.list(nameFilter);
    type NameFilteredNames = Assert<Equal<typeof nameFilteredNames, JavaArray<string> | null>>;
    // @ts-expect-error File.list returns null for a non-directory or an I/O error.
    listedNames.length;
    // @ts-expect-error File.listFiles returns null for a non-directory or an I/O error.
    listedFiles.length;
    if (listedFiles !== null) {
        const listedFile: Packages.java.io.File = listedFiles[0];
    }
    // @ts-expect-error File.list requires FilenameFilter, not FileFilter.
    javaFile.list(directoryFilter);
    // @ts-expect-error FileFilter does not implement FilenameFilter.
    const swappedNameFilter: Packages.java.io.FilenameFilter = directoryFilter;
    // @ts-expect-error FilenameFilter does not implement FileFilter.
    const swappedDirectoryFilter: Packages.java.io.FileFilter = nameFilter;
    // @ts-expect-error listFiles overloads are ambiguous for a plain one-argument function.
    javaFile.listFiles(pathname => pathname.isDirectory());
    // @ts-expect-error listFiles overloads are ambiguous for a plain two-argument function.
    javaFile.listFiles((directory, name) => name.endsWith(".txt"));
    // @ts-expect-error MethodWrapper does not implement FileFilter.
    javaFile.listFiles(JavaWrapper.methodToJava((pathname: Packages.java.io.File) => true));
    // @ts-expect-error MethodWrapper does not implement FilenameFilter.
    javaFile.list(JavaWrapper.methodToJava((directory: Packages.java.io.File, name: string) => true));
    // @ts-expect-error FilenameFilter callbacks must return booleans.
    javaFile.list((directory, name) => name.length);
    // @ts-expect-error A File constructor does not accept a number.
    new JavaFile(42);
    const unknownJavaClass = Java.type("not.a.KnownClass");
    type UnknownJavaClass = Assert<Equal<typeof unknownJavaClass, unknown>>;
    // @ts-expect-error Unknown classes require an explicit type assertion.
    new unknownJavaClass();
    const minecraftClass = Java.type("net.minecraft.client.Minecraft");
    type MinecraftFallback = Assert<NotAny<typeof minecraftClass>>;
    minecraftClass.getInstance();
    Packages.net.minecraft.client.Minecraft.getInstance();

    const ints = Java.to([1, 2, 3], "int[]");
    type IntArray = Assert<Equal<typeof ints, JavaArray<int>>>;
    const numbers = Java.from(ints);
    type IntElements = Assert<Equal<typeof numbers, int[]>>;
    const parsedInts = Java.to(JSON.parse("[1, 2]"), "int[]");
    type ParsedIntArray = Assert<Equal<typeof parsedInts, JavaArray<int>>>;
    const anyElements: any[] = [1, 2];
    const convertedAnyElements = Java.to(anyElements, "int[]");
    type ConvertedAnyElements = Assert<Equal<typeof convertedAnyElements, JavaArray<int>>>;
    const parsedMatrix = Java.to(JSON.parse("[[1], [2]]"), "int[][]");
    type ParsedMatrix = Assert<Equal<typeof parsedMatrix, JavaArray<JavaArray<int>>>>;
    const anyRows: any[] = [[1], [2]];
    const convertedAnyRows = Java.to(anyRows, "int[][]");
    type ConvertedAnyRows = Assert<Equal<typeof convertedAnyRows, JavaArray<JavaArray<int>>>>;
    const nestedAnyElements: any[][] = [[1], [2]];
    const convertedNestedAnyElements = Java.to(nestedAnyElements, "int[][]");
    type ConvertedNestedAnyElements = Assert<Equal<typeof convertedNestedAnyElements, JavaArray<JavaArray<int>>>>;
    // @ts-expect-error Named primitive conversions retain their element type with untyped input.
    convertedAnyElements[0].toUpperCase();
    // @ts-expect-error Integer arrays reject string elements.
    Java.to(["wrong"], "int[]");
    const matrix = Java.to([[1], [2]], "int[][]");
    type Matrix = Assert<Equal<typeof matrix, JavaArray<JavaArray<int>>>>;
    // @ts-expect-error Nested array elements must also be numeric.
    Java.to([["wrong"]], "int[][]");
    const javaStrings = Java.to(["hey"], "java.lang.String[]");
    type StringArray = Assert<Equal<typeof javaStrings, JavaArray<string>>>;
    const jsStrings = Java.from(javaStrings);
    type StringElements = Assert<Equal<typeof jsStrings, string[]>>;
    const nullableStrings = Java.to(["s", null], "java.lang.String[]");
    type NullableStringArray = Assert<Equal<typeof nullableStrings, JavaArray<string | null>>>;
    const nullableRows = Java.to([null, [1]], "int[][]");
    type NullableMatrixRows = Assert<Equal<typeof nullableRows, JavaArray<JavaArray<int> | null>>>;
    const nullableStringMatrix = Java.to([null, ["s", null]], "java.lang.String[][]");
    type NullableStringMatrix = Assert<Equal<typeof nullableStringMatrix, JavaArray<JavaArray<string | null> | null>>>;
    const nullableStringElements = Java.from(nullableStrings);
    type NullableStringElements = Assert<Equal<typeof nullableStringElements, (string | null)[]>>;
    // @ts-expect-error Converted reference arrays retain null elements.
    nullableStrings[0].toUpperCase();
    // @ts-expect-error Converted multidimensional arrays retain null rows.
    nullableRows[0].length;
    // @ts-expect-error Primitive arrays cannot contain null.
    Java.to([1, null], "int[]");
    // @ts-expect-error Nested primitive arrays cannot contain null elements.
    Java.to([[1, null]], "int[][]");
    const JavaStringArray = Java.type("java.lang.String[]");
    const stringSlots = new JavaStringArray(1);
    // @ts-expect-error Java reference slots start out null.
    stringSlots[0].toUpperCase();
    const rows = new (Java.type("int[][]"))(1);
    type EmptyRows = Assert<Equal<typeof rows, JavaArray<JavaArray<int> | null>>>;
    stringSlots[0] = "hey";
    const firstString: string = stringSlots[0];
    const copiedStrings = Java.to(["hey"], JavaStringArray);
    type CopiedStrings = Assert<Equal<typeof copiedStrings, JavaArray<string>>>;
    const copiedNullableStrings = Java.to(["s", null], JavaStringArray);
    type CopiedNullableStrings = Assert<Equal<typeof copiedNullableStrings, JavaArray<string | null>>>;
    const JavaIntMatrix = Java.type("int[][]");
    const copiedRows = Java.to([[1]], JavaIntMatrix);
    type CopiedRows = Assert<Equal<typeof copiedRows, JavaArray<JavaArray<int>>>>;
    const copiedNullableRows = Java.to([null, [1]], JavaIntMatrix);
    type CopiedNullableRows = Assert<Equal<typeof copiedNullableRows, JavaArray<JavaArray<int> | null>>>;
    const stringMatrix = Java.to([["a"], ["b"]], "java.lang.String[][]");
    type StringMatrix = Assert<Equal<typeof stringMatrix, JavaArray<JavaArray<string>>>>;
    // @ts-expect-error String arrays reject numbers.
    stringSlots[0] = 42;
    // @ts-expect-error String array conversion rejects numbers.
    Java.to([42], "java.lang.String[]");
    // @ts-expect-error Nested string arrays reject numbers.
    Java.to([[1]], "java.lang.String[][]");
    const javaList = null as unknown as JavaList<string>;
    const mapped = javaList.map(value => value.length);
    type ForeignArrayPrototype = Assert<Equal<typeof mapped, number[]>>;
    const listLength: number = javaList.length;
    const filtered: string[] = javaList.filter(value => value.length > 0);
    javaList.forEach(value => {
        type ConsumerArgument = Assert<Equal<typeof value, string>>;
    });
    javaList.forEach(JavaWrapper.methodToJava((value: string) => {}));
    javaList.removeIf(value => value.length === 0);
    javaList.replaceAll(value => value.toUpperCase());
    javaList.sort((first, second) => first.localeCompare(second));
    javaList.replaceAll(Packages.java.util.function.UnaryOperator.identity());
    javaList.removeIf(Packages.java.util.function.Predicate.isEqual("x"));
    // @ts-expect-error MethodWrapper does not implement UnaryOperator.
    javaList.replaceAll(JavaWrapper.methodToJava((value: string) => value.toUpperCase()));
    // @ts-expect-error Java Consumer arguments retain the collection element type.
    javaList.forEach((value: number) => {});
    // @ts-expect-error Predicates must return booleans.
    javaList.removeIf(value => value);
    // @ts-expect-error Unary operators must return the collection element type.
    javaList.replaceAll(value => value.length);
    // @ts-expect-error Comparators must return numbers.
    javaList.sort((first, second) => first);
    const javaMap = null as unknown as JavaMap<string, number>;
    const maybeValue = javaMap.get("missing");
    type MapNullability = Assert<Equal<typeof maybeValue, number | null>>;
    // @ts-expect-error A Java Map lookup may return null.
    const missingValue: number = maybeValue;
    const updatedMap = javaMap.set("answer", 42);
    type ForeignMapPrototype = Assert<Equal<typeof updatedMap, typeof javaMap>>;
    const mapSize: number = javaMap.size();
    javaMap.forEach((key, value) => {
        type MapKey = Assert<Equal<typeof key, string>>;
        type MapValue = Assert<Equal<typeof value, number>>;
    });
    const absent = javaMap.computeIfAbsent("answer", key => key.length);
    type AbsentResult = Assert<Equal<typeof absent, number>>;
    const maybeAbsent = javaMap.computeIfAbsent("answer", key => null);
    type MaybeAbsentResult = Assert<Equal<typeof maybeAbsent, number | null>>;
    javaMap.replaceAll((key, value) => value + key.length);
    const merged = javaMap.merge("answer", 1, (first, second) => first + second > 10 ? null : first + second);
    type MergedResult = Assert<Equal<typeof merged, number | null>>;
    const computed = javaMap.compute("answer", (key, value) => value === null ? 1 : value + 1);
    type ComputedResult = Assert<Equal<typeof computed, number | null>>;
    const present = javaMap.computeIfPresent("answer", (key, value) => value > 1 ? value : null);
    type PresentResult = Assert<Equal<typeof present, number | null>>;
    javaMap.compute("answer", () => null);
    javaMap.computeIfPresent("answer", () => null);
    javaMap.merge("answer", 1, () => null);
    const previous = javaMap.put("answer", 1);
    type PutResult = Assert<Equal<typeof previous, number | null>>;
    const removedValue = javaMap.remove("answer");
    type RemoveResult = Assert<Equal<typeof removedValue, number | null>>;
    const replacedValue = javaMap.replace("answer", 2);
    type ReplaceResult = Assert<Equal<typeof replacedValue, number | null>>;
    // @ts-expect-error put returns null for a new key.
    previous.toFixed();
    // @ts-expect-error remove returns null for a missing key.
    removedValue.toFixed();
    // @ts-expect-error compute passes null when the key is missing.
    javaMap.compute("answer", (key, value) => value + 1);
    // @ts-expect-error merge does not accept a null value.
    (null as unknown as JavaMap<string, number | null>).merge("answer", null, (first, second) => first);
    const scoreMap: Packages.java.util.Map<string, number> = new Packages.java.util.HashMap<string, number>();
    scoreMap.put("score", 1);
    const indexedScore = scoreMap["score"];
    type IndexedScore = Assert<Equal<typeof indexedScore, number | undefined>>;
    const scoreLookup = scoreMap.get("score");
    type ScoreLookup = Assert<Equal<typeof scoreLookup, number | null>>;
    const scoreCount: number = scoreMap.size();
    const sameScoreMap = scoreMap.set("score", 2);
    type ScoreMapSet = Assert<Equal<typeof sameScoreMap, typeof scoreMap>>;
    const hasScore: boolean = scoreMap.has("score");
    const deletedScore: boolean = scoreMap.delete("score");
    const scoreKeys: string[] = [...scoreMap.keys()];
    const scoreEntries: [string, number][] = [...scoreMap.entries()];
    // @ts-expect-error Indexed reads miss with undefined.
    const missingScore: number = scoreMap["missing"];
    for (const [key, value] of javaMap) {
        type IteratedKey = Assert<Equal<typeof key, string>>;
        type IteratedValue = Assert<Equal<typeof value, number>>;
    }
    // @ts-expect-error Java Map callbacks use key/value order and preserve their types.
    javaMap.forEach((key: number, value: string) => {});
    // @ts-expect-error Function return types are checked.
    javaMap.computeIfAbsent("answer", key => key);

    const ArrayList = Java.type("java.util.ArrayList");
    const strings = new ArrayList<string>();
    strings.add("hello");
    strings.forEach(value => {
        type GeneratedConsumerArgument = Assert<Equal<typeof value, string>>;
    });
    strings.replaceAll(value => value.toUpperCase());
    const firstLength = strings.stream().map(value => value.length).findFirst().orElse(0);
    type GeneratedFunctionResult = Assert<Equal<typeof firstLength, number>>;
    const wrappedLength = strings.stream().map(JavaWrapper.methodToJava((value: string) => value.length)).findFirst().orElse(0);
    type WrappedFunctionResult = Assert<Equal<typeof wrappedLength, number>>;
    const multiMapped = Packages.java.util.List.of("x").stream().mapMulti<string>((value, output) => {
        type MapMultiInput = Assert<Equal<typeof value, string>>;
        type MapMultiOutput = Assert<Equal<typeof output, Packages.java.util.function.Consumer<string>>>;
        output.accept(value);
        // @ts-expect-error The output consumer retains the mapMulti result type.
        output.accept(42);
    });
    type MapMultiResult = Assert<Equal<typeof multiMapped, Packages.java.util.stream.Stream<string>>>;
    const optional = Packages.java.util.Optional.of("present");
    const supplied = optional.orElseGet(() => "fallback");
    type SupplierResult = Assert<Equal<typeof supplied, string>>;
    const identityResult = strings.stream().map(Packages.java.util.function.Function.identity()).findFirst().orElse("");
    type IdentityResult = Assert<Equal<typeof identityResult, string>>;
    strings.forEach(JavaWrapper.methodToJava((value: string) => {}));
    strings.sort(JavaWrapper.methodToJava((first: string, second: string) => first.localeCompare(second)));
    strings.replaceAll(Packages.java.util.function.UnaryOperator.identity());
    optional.ifPresent(value => {});
    const javaStringArray = strings.toArray(length => new JavaStringArray(length));
    type ToArrayResult = Assert<Equal<typeof javaStringArray, JavaArray<string | null>>>;
    const collection = strings as JavaCollection<string>;
    const fromList = Java.from(javaList);
    type FromList = Assert<Equal<typeof fromList, string[]>>;
    const fromCollection = Array.from(collection);
    type FromCollection = Assert<Equal<typeof fromCollection, string[]>>;
    const arrayOrList = Math.random() < 0.5 ? javaStrings : javaList;
    const fromEither = Java.from(arrayOrList);
    type FromEither = Assert<Equal<typeof fromEither, string[]>>;
    // @ts-expect-error
    Java.from(collection);
    // @ts-expect-error
    Java.from(null as unknown as JavaSet<string>);
    const collectionArray = collection.toArray(length => new JavaStringArray(length + 1));
    type CollectionToArray = Assert<Equal<typeof collectionArray, JavaArray<string | null>>>;
    const listArray = javaList.toArray(length => new JavaStringArray(length + 1));
    type ListToArray = Assert<Equal<typeof listArray, JavaArray<string | null>>>;
    const emptyStrings = new ArrayList<string>();
    const emptyCollection: JavaCollection<string> = emptyStrings;
    const prefilledCollectionArray = emptyCollection.toArray(length => Java.to(["spare"], "java.lang.String[]"));
    type PrefilledCollectionArray = Assert<Equal<typeof prefilledCollectionArray, JavaArray<string | null>>>;
    const prefilledGeneratedArray = emptyStrings.toArray(length => Java.to(["spare"], "java.lang.String[]"));
    type PrefilledGeneratedArray = Assert<Equal<typeof prefilledGeneratedArray, JavaArray<string | null>>>;
    // @ts-expect-error An empty collection writes a null terminator even into a prefilled array.
    prefilledCollectionArray[0].toUpperCase();
    // @ts-expect-error Generated collections also write null terminators into prefilled arrays.
    prefilledGeneratedArray[0].toUpperCase();
    const streamArray = strings.stream().toArray(length => Java.to(["hello"], "java.lang.String[]"));
    type StreamToArray = Assert<Equal<typeof streamArray, JavaArray<string>>>;
    // @ts-expect-error Oversized array generators can leave null spare slots.
    collectionArray[1].toUpperCase();
    // @ts-expect-error List array generators can also leave null spare slots.
    listArray[1].toUpperCase();
    const numberList = Packages.java.util.List.of(1, 2);
    const total = numberList.stream().reduce(0, (first, second) => first + second);
    type ReduceResult = Assert<Equal<typeof total, number>>;
    const files = null as unknown as JavaList<Packages.java.io.File>;
    files.sort(Packages.java.util.Comparator.naturalOrder());
    new Packages.java.lang.Thread(JavaWrapper.methodToJava(() => {}));
    // @ts-expect-error Threads would call a plain function off the script thread.
    new Packages.java.lang.Thread(() => {});
    // @ts-expect-error Runnable does not pass callback arguments.
    new Packages.java.lang.Thread((value: number) => {});
    // @ts-expect-error The thread pool runs tasks on another thread.
    (null as unknown as JsMacrosThreadPool).runTask(() => {});
    // @ts-expect-error World scanners keep their filters.
    new Packages.xyz.wagyourtail.jsmacros.client.api.classes.worldscanner.WorldScanner(null, () => true, null);
    // @ts-expect-error Async Java APIs call plain functions off the script thread.
    Packages.java.util.concurrent.CompletableFuture.supplyAsync(() => 1);
    // @ts-expect-error Generated UnaryOperator callbacks must return the element type.
    strings.replaceAll(value => value.length);
    // @ts-expect-error MethodWrapper does not implement UnaryOperator.
    strings.replaceAll(JavaWrapper.methodToJava((value: string) => value.toUpperCase()));
    strings.removeIf(JavaWrapper.methodToJava((value: string) => value.length === 0));
    strings.stream().filter(JavaWrapper.methodToJava((value: string) => value.length > 0));
    // @ts-expect-error Wrapped predicates must return booleans.
    strings.removeIf(JavaWrapper.methodToJava((value: string) => value.length));
    // @ts-expect-error Wrapped comparators must return numbers.
    strings.sort(JavaWrapper.methodToJava((first: string, second: string) => "wrong"));
    // @ts-expect-error Wrapped comparators receive two elements.
    strings.sort(JavaWrapper.methodToJava((first: string, second: number) => second));
    const missingFile = Packages.java.util.Optional.empty<Packages.java.io.File>().orElse(null);
    type OptionalNullFallback = Assert<Equal<typeof missingFile, Packages.java.io.File | null>>;
    const presentFile = Packages.java.util.Optional.of(new JavaFile("a.txt")).orElse(new JavaFile("b.txt"));
    type OptionalFallback = Assert<Equal<typeof presentFile, Packages.java.io.File>>;
    const fallbackText = optional.orElse("fallback");
    type OptionalInference = Assert<Equal<typeof fallbackText, string>>;
    // @ts-expect-error A null fallback can return null.
    missingFile.getName();
    // @ts-expect-error The fallback must match the Optional type.
    optional.orElse(42);
    // @ts-expect-error MethodWrapper does not implement BinaryOperator.
    numberList.stream().reduce(0, JavaWrapper.methodToJava((first: number, second: number) => first + second));
    // @ts-expect-error MethodWrapper does not implement IntFunction.
    strings.toArray(JavaWrapper.methodToJava((length: number) => new JavaStringArray(length)));
    // @ts-expect-error toArray needs a Java array.
    strings.toArray(length => ["x"]);
    // @ts-expect-error Predicates must return booleans.
    strings.stream().filter(value => value.length);
    // @ts-expect-error Generated Supplier callbacks retain their return type.
    optional.orElseGet(() => 42);
    const HashMap = Java.type("java.util.HashMap");
    const scores = new HashMap<string, number>();
    const score = scores.get("missing");
    type GeneratedMapGet = Assert<Equal<typeof score, number | null>>;
    const oldScore = scores.put("a", 1);
    type GeneratedMapPut = Assert<Equal<typeof oldScore, number | null>>;
    const removedScore = scores.remove("a");
    type GeneratedMapRemove = Assert<Equal<typeof removedScore, number | null>>;
    const absentScore = scores.computeIfAbsent("a", key => key.length);
    type GeneratedAbsent = Assert<Equal<typeof absentScore, number>>;
    const maybeScore = scores.computeIfAbsent("a", key => null);
    type GeneratedMaybeAbsent = Assert<Equal<typeof maybeScore, number | null>>;
    const computedScore = scores.compute("a", (key, value) => value === null ? 1 : value + 1);
    type GeneratedCompute = Assert<Equal<typeof computedScore, number | null>>;
    const mergedScore = scores.merge("a", 1, (first, second) => first + second);
    type GeneratedMerge = Assert<Equal<typeof mergedScore, number | null>>;
    scores.compute("a", () => null);
    scores.computeIfPresent("a", (key, value) => value > 1 ? value : null);
    scores.merge("a", 1, () => null);
    const indexedHashScore = scores["a"];
    type GeneratedIndex = Assert<Equal<typeof indexedHashScore, number | undefined>>;
    // @ts-expect-error HashMap.get may return null.
    score.toFixed();
    // @ts-expect-error HashMap.compute passes null when the key is missing.
    scores.compute("a", (key, value) => value + 1);
    const primitiveValue = (null as unknown as Packages.it.unimi.dsi.fastutil.bytes.Byte2ByteFunction).get(1);
    type PrimitiveMapValue = Assert<Equal<typeof primitiveValue, number>>;
    const loadedClass = Packages.java.lang.Class.forName("java.lang.String", true, null);
    type LoadedClass = Assert<Equal<typeof loadedClass, typeof Packages.java.lang.String.class>>;
    const namedClass = Packages.java.lang.Class.forName("java.lang.String");
    type NamedClass = Assert<Equal<typeof namedClass, typeof loadedClass>>;
    const moduleClass = Packages.java.lang.Class.forName(JavaFile.class.getModule(), "java.lang.String");
    type ModuleClass = Assert<Equal<typeof moduleClass, typeof loadedClass | null>>;
    // @ts-expect-error Class.forName(module, name) returns null when the module has no matching class.
    moduleClass.getName();
    if (moduleClass !== null) {
        const className: string = moduleClass.getName();
    }
    const removed = strings.remove(0);
    type GenericConstructor = Assert<Equal<typeof removed, string>>;
    // @ts-expect-error Generic Java classes retain their element type.
    strings.add(42);
    const location = Packages.java.lang.reflect.AccessFlag$Location.FIELD;
    type NestedJava25Enum = Assert<Equal<typeof location, Packages.java.lang.reflect.AccessFlag$Location>>;

    const IntArray = Java.type("int[]");
    const allocated = new IntArray(2);
    type AllocatedArray = Assert<Equal<typeof allocated, JavaArray<int>>>;
    const copied = Java.to([1, 2], IntArray);
    type CopiedArray = Assert<Equal<typeof copied, JavaArray<int>>>;
    // @ts-expect-error Class-based conversion also checks element types.
    Java.to(["wrong"], IntArray);
    // @ts-expect-error Class-based primitive conversion also rejects null.
    Java.to([1, null], IntArray);

    const scanner = World.getWorldScanner()
        .withStateFilter("isAir").is(false)
        .andBlockFilter("getHardness").is(">", 0)
        .andBlockFilter("getId").is("ENDS_WITH", "ore")
        .build();
    type Scanner = Assert<Equal<typeof scanner, WorldScanner>>;
    // @ts-expect-error Only zero-argument primitive-returning helper methods are filterable.
    World.getWorldScanner().withBlockFilter("getDefaultState");
    // @ts-expect-error Unknown helper methods are rejected.
    World.getWorldScanner().withStateFilter("notAMethod");
    // @ts-expect-error Boolean filters require booleans.
    World.getWorldScanner().withStateFilter("isAir").is("false");
    // @ts-expect-error Numeric filters require numeric comparisons.
    World.getWorldScanner().withBlockFilter("getHardness").is(">", "hard");
    // @ts-expect-error String comparison operators are checked.
    World.getWorldScanner().withBlockFilter("getId").is("INVALID", "stone");
}
