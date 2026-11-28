import com.feralenterprises.raccoon.research.ds1.Account;
import com.feralenterprises.raccoon.research.ds1.Catalog;
import com.feralenterprises.raccoon.research.ds1.Plan;
import com.feralenterprises.raccoon.research.ds1.Planner;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Map;
import pf.MembershipGuard;

public final class MembershipRed {
    public static void main(String[] args) throws Exception {
        Plan plan = new Planner(Catalog.loadDefault()).plan(Account.parse(Files.readString(Path.of(args[0]))));
        Map<?, ?> options = (Map<?, ?>) plan.summary.get("routeChoices");
        ArrayList<String> selected = new ArrayList<>();
        for (Object id : options.values()) selected.add(String.valueOf(id));
        System.out.println("Original preferred plank route " + options.get("item:plank"));
        MembershipGuard.verify(selected);
    }
}
