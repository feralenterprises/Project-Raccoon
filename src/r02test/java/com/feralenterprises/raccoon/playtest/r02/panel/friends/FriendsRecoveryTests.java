package com.feralenterprises.raccoon.playtest.r02.panel.friends;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.Container;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerObservation;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerState;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.playtest.r02.fixture.EvidenceStatus;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.Ownership;
import com.feralenterprises.raccoon.playtest.r02.fixture.SkillObservation;
import com.feralenterprises.raccoon.playtest.r02.shared.FriendsPreferences;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;

public final class FriendsRecoveryTests {
	private static final AccountScope A = AccountScope.of("live-111111111111", 1);
	private static final AccountScope B = AccountScope.of("live-222222222222", 2);
	private static final Instant TIME = Instant.parse("2026-11-30T00:00:00Z");
	private static int passed;

	public static void main(String[] args) throws Exception {
		collection();
		methods();
		preferences();
		System.out.println("FriendsRecoveryTests: " + passed + " passed");
	}

	private static void collection() {
		int normal = 20663, variant = 24847;
		var read = Evidence.verified(false, TIME, "Personal Collection Log page");
		var positive = Evidence.verified(true, TIME, "Personal Collection Log page");
		var generated = FixtureSnapshot.builder(A).collectionPageItem("all pets", normal, read).build();
		check(state(generated, normal, variant).value() == Ownership.NOT_OBTAINED, "explicit fully read page slot");
		check(state(FixtureSnapshot.builder(A).collectionPageItem("unrelated", normal, read).build(), normal, variant).status()
			== EvidenceStatus.UNKNOWN, "no absence from unrelated page");
		check(state(FixtureSnapshot.builder(A).collectionPageItem("all pets", 999, read).build(), normal, variant).status()
			== EvidenceStatus.UNKNOWN, "missing pet row");
		var both = FixtureSnapshot.builder(A).collectionPageItem("all pets", normal, read)
			.collectionPageItem("skilling pets", variant, positive).build();
		check(state(both, normal, variant).value() == Ownership.OBTAINED, "alias unlock wins");
		var old = FixtureSnapshot.builder(A).collectionPageItem("all pets", normal, read)
			.collectionUnlockName("name:someone", Evidence.verified("Someone", TIME.plusSeconds(1), "Game chat Collection Log notice")).build();
		check(state(old, normal, variant).status() == EvidenceStatus.STALE, "new unlock makes older absence historical");
		var refreshed = FixtureSnapshot.builder(A).collectionPageItem("all pets", normal,
			Evidence.verified(false, TIME.plusSeconds(2), "Personal Collection Log page"))
			.collectionUnlockName("name:someone", Evidence.verified("Someone", TIME.plusSeconds(1), "Game chat Collection Log notice")).build();
		check(state(refreshed, normal, variant).status() == EvidenceStatus.VERIFIED, "fresh slot after notice");
		var saved = FixtureSnapshot.builder(AccountScope.of(A.account(), 3))
			.collectionPageItem("all pets", variant, Evidence.stale(true, TIME, "Saved observation"))
			.collectionPageItem("skilling pets", normal, read).build();
		check(state(saved, normal, variant).status() == EvidenceStatus.STALE
			&& state(saved, normal, variant).value() == Ownership.OBTAINED, "saved unlock retained with original freshness");
		check(state(FixtureSnapshot.builder(B).build(), normal, variant).status() == EvidenceStatus.UNKNOWN, "account B starts unknown");
		check(state(FixtureSnapshot.builder(AccountScope.signedOut(4)).collectionPageItem("all pets", normal, positive)
			.build(), normal, variant).status() == EvidenceStatus.UNKNOWN, "signed-out evidence ignored");
	}

	private static Evidence<Ownership> state(FixtureSnapshot snap, int normal, int variant) {
		return PetHuntEvidence.ownership(snap, "rocky", List.of(normal, variant));
	}

	private static void methods() {
		var base = able(A, "woodcutting", 40).container(carried(Map.of(1351, 1L))).build();
		check(PetHuntEvidence.access(base, "beaver", "Willow trees").equals("Known requirements met"), "eligible willow on carried axe");
		check(PetHuntEvidence.access(base, "beaver", "Yew trees").equals("Needs 60 base woodcutting"), "known Yew requirement");
		check(PetHuntEvidence.access(able(A, "woodcutting", 40).membersWorld(Evidence.verified(false, TIME, "Game world"))
			.build(), "beaver", "Willow trees").equals("Members world required"), "free world excluded");
		check(PetHuntEvidence.access(able(A, "woodcutting", 40).membersWorld(Evidence.stale(true, TIME, "Saved"))
			.build(), "beaver", "Willow trees").contains("unconfirmed"), "stale member evidence excluded");
		check(PetHuntEvidence.access(able(A, "woodcutting", 40).skill("woodcutting",
			new SkillObservation(Evidence.stale(80, TIME, "Saved"), Evidence.unknown())).build(),
			"beaver", "Yew trees").contains("unconfirmed"), "saved level never unlocks a method");
		check(PetHuntEvidence.access(able(A, "woodcutting", 40).container(carried(Map.of(6739, 1L))).build(),
			"beaver", "Willow trees").equals("Usable ordinary axe unconfirmed"), "axe requirement checked");
		check(PetHuntEvidence.access(able(A, "fishing", 25).container(carried(Map.of(309, 1L))).build(),
			"heron", "Fly fishing").equals("Carry a fly fishing rod and feathers"), "missing bait");
		check(PetHuntEvidence.access(able(A, "fishing", 25).container(carried(Map.of(309, 1L, 314, 15L))).build(),
			"heron", "Fly fishing").equals("Requirements met for trout"), "levels distinguish trout and salmon");
		check(PetHuntEvidence.access(able(A, "fishing", 30).container(carried(Map.of(309, 1L, 314, 15L))).build(),
			"heron", "Fly fishing").equals("Requirements met for trout and salmon"), "both eligible catches");
		check(PetHuntEvidence.access(able(A, "thieving", 26).build(), "rocky", "Fruit stall").equals("Known requirements met"),
			"fruit stall at 26");
		check(PetHuntEvidence.access(able(A, "thieving", 26).build(), "rocky", "Seed stall").equals("Needs 27 base thieving"),
			"seed stall at 26");
	}

	private static FixtureSnapshot.Builder able(AccountScope scope, String skill, int level) {
		return FixtureSnapshot.builder(scope).membersWorld(Evidence.verified(true, TIME, "Game world"))
			.accountType(Evidence.verified(FixtureSnapshot.AccountType.REGULAR, TIME, "Game mode"))
			.skill(skill, new SkillObservation(Evidence.verified(level, TIME, "Current base level"), Evidence.unknown()));
	}

	private static ContainerObservation carried(Map<Integer, Long> items) {
		return new ContainerObservation(Container.INVENTORY, ContainerState.CURRENT, TIME, "Game client", items);
	}

	private static void preferences() throws Exception {
		Properties first = new Properties();
		var writing = config(first);
		writing.save(A, Set.of("rocky"), "beaver");
		writing.save(B, Set.of("heron"), null);
		writing.save(AccountScope.signedOut(3), Set.of("rocky"), "rocky");
		writing.save(AccountScope.of("A", 4), Set.of("rocky"), "rocky");
		check(first.size() == 2, "configuration accepts only authenticated keys");
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		first.store(bytes, null);
		Properties reloaded = new Properties();
		reloaded.load(new ByteArrayInputStream(bytes.toByteArray()));
		var reading = config(reloaded);
		var same = reading.load(AccountScope.of(A.account(), 5));
		check(same.wishlist.equals(List.of("rocky")) && "beaver".equals(same.hunt), "restart restores independent hunt and wishlist");
		var other = reading.load(B);
		check(other.wishlist.equals(List.of("heron")) && other.hunt == null, "account isolation");
		reading.save(A, Set.of("rocky"), null);
		check(reading.load(A).hunt == null && reading.load(A).wishlist.equals(List.of("rocky")), "stop hunt persists independently");
		reloaded.setProperty(A.account(), "malformed\nW rocky\nA heron");
		check(reading.load(A).wishlist.isEmpty() && reading.load(A).hunt == null, "unknown format is ignored");
	}

	private static FriendsPreferences config(Properties values) {
		return new FriendsPreferences(values::getProperty, values::setProperty);
	}

	private static void check(boolean result, String meaning) {
		if (!result) throw new AssertionError(meaning);
		passed++;
	}
}
