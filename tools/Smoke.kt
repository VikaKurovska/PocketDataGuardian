import com.pocket.guardian.*
fun main(){
val c0=Case("TC-01","Clean data","U0002","2026-08-26","2026-09-08",listOf(),listOf(Tx("E00027","2026-08-26","2026-08-26","Metro ticket","Transport",1117),Tx("E00028","2026-08-28","2026-08-28","Bolt","Transport",3420),Tx("E00029","2026-09-01","2026-09-01","Mall Shop","Shopping",2618)),7155,listOf(),false)
check(Guardian.passes(c0)); println("TC-01 PASS")
val c1=Case("TC-02","Possible duplicate","U0016","2026-08-25","2026-09-07",listOf(),listOf(Tx("E00219","2026-08-25","2026-08-25","Shell","Transport",451),Tx("E00220","2026-08-26","2026-08-26","Zalando","Shopping",3728),Tx("E00221","2026-08-27","2026-08-27","Lidl","Groceries",3097),Tx("E00222","2026-09-01","2026-09-01","Rewe","Groceries",3500),Tx("E00223","2026-09-03","2026-09-03","IKEA","Shopping",1110),Tx("E00224","2026-09-05","2026-09-05","Shell","Transport",2207),Tx("E00225","2026-09-07","2026-09-07","Cinema City","Entertainment",1470),Tx("E00226","2026-09-07","2026-09-07","Cinema City","Entertainment",1470)),17033,listOf("E00226"),true)
check(Guardian.passes(c1)); println("TC-02 PASS")
val c2=Case("TC-03","Incomplete sync","U0001","2026-08-18","2026-08-31",listOf("E00009","E00012"),listOf(Tx("E00006","2026-08-18","2026-08-18","Bistro Olive","Dining",2140),Tx("E00007","2026-08-23","2026-08-31","IKEA","Shopping",10564),Tx("E00008","2026-08-23","2026-08-31","Rewe","Groceries",6024)),18728,listOf(),true)
check(Guardian.passes(c2)); println("TC-03 PASS")
check(Guardian.analyze(c1,setOf("E00226")).total==15563);check(!Guardian.analyze(c1,setOf("E00226")).blocked);println("Confirmation PASS")
}
