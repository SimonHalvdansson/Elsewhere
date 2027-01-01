# WorkManager initializes at startup. Room instantiates this generated class
# by reflection, so preserve its constructor in both optimized builds.
-keep class androidx.work.impl.WorkDatabase_Impl {
    public <init>();
}
