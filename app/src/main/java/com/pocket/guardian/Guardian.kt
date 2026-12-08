package com.pocket.guardian

data class Tx(val id:String,val date:String,val imported:String,val merchant:String,val category:String,val cents:Int)
data class Case(val id:String,val title:String,val user:String,val start:String,val end:String,val sync:List<String>,val transactions:List<Tx>,val expectedTotal:Int,val expectedDuplicates:List<String>,val expectedBlocked:Boolean)
data class Result(val total:Int,val duplicates:List<Tx>,val blocked:Boolean,val categories:Map<String,Int>)
object Guardian {
    fun analyze(c:Case, excluded:Set<String> = emptySet(), corrections:Map<String,String> = emptyMap()):Result {
        val rows=c.transactions.filter { it.date in c.start..c.end && it.imported<=c.end && it.id !in excluded }
        val duplicates=rows.sortedBy { it.id }.groupBy { Triple(it.date,it.merchant.trim().lowercase(),it.cents) }.values.flatMap { it.drop(1) }
        return Result(rows.sumOf { it.cents },duplicates,c.sync.isNotEmpty() || duplicates.isNotEmpty() || rows.isEmpty(),rows.groupBy { corrections[it.id] ?: it.category }.mapValues { (_,v)->v.sumOf { it.cents } })
    }
    fun passes(c:Case):Boolean { val r=analyze(c); return r.total==c.expectedTotal && r.duplicates.map { it.id }.toSet()==c.expectedDuplicates.toSet() && r.blocked==c.expectedBlocked }
}
