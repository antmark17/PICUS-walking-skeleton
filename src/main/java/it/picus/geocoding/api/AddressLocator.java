package it.picus.geocoding.api;

import it.picus.anncsu.api.AddressQuery;

/** Registry-facing entry point: ANNCSU first, Geoapify only when ANNCSU has no usable coordinates. */
public interface AddressLocator {
    LocatedAddress locate(AddressQuery query);
}
