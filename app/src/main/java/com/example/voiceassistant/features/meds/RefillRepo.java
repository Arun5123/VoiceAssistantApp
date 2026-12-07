package com.example.voiceassistant.features.meds;

/** Where the tablet counts and the pharmacy live ({@link RefillStore} on the phone, in memory in tests). */
interface RefillRepo {
    MedsStock load();

    void save(MedsStock stock);

    /** An in-memory repo (tests, and MedsFeature built with an in-memory medicine book). */
    static RefillRepo memory() {
        return new RefillRepo() {
            private MedsStock stock = new MedsStock();

            @Override
            public MedsStock load() {
                return stock;
            }

            @Override
            public void save(MedsStock s) {
                stock = s;
            }
        };
    }
}
