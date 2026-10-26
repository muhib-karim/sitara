# Minified/non-debuggable profile generation retains original-input class/member descriptors.
# Descriptor-changing R8 optimization must be disabled as well as name obfuscation.
# Performance is measured only on the separate fully optimized benchmark variant.
-dontobfuscate
-dontoptimize
