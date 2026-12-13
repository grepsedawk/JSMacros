
declare namespace Packages {

    /** Minecraft internals are unchecked; this fallback supports Mojang package names and legacy intermediary names. */
    namespace net {

        export const minecraft: McPackage;
        type McPackage = JavaPackageColoring & {
            [name: string]: McPackage & McClass;
        };
        interface McClass extends java.lang.Object, Record<string, any> {
            new (...args: any[]): any;
            readonly class: JavaClass;
        }

    }

}


