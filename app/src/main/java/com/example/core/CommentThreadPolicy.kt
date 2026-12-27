package com.example.core

data class CommentThreadNode(val id:String,val parentId:String="")
data class CommentThreadRow(val id:String,val parentId:String?,val depth:Int,val directReplies:Int)

/** Stable preorder from server ordering. Deleted parents and corrupt cycles become safe roots. */
object CommentThreadPolicy {
    fun rows(nodes:List<CommentThreadNode>):List<CommentThreadRow>{
        val unique=nodes.filter{it.id.isNotBlank()}.distinctBy{it.id}
        val ids=unique.mapTo(hashSetOf()){it.id}
        val children=unique.groupBy{node->node.parentId.takeIf{it!=node.id&&it in ids}}
        val visited=hashSetOf<String>()
        val ordered=mutableListOf<CommentThreadRow>()
        data class Pending(val node:CommentThreadNode,val parent:String?,val depth:Int)
        fun traverse(root:CommentThreadNode){
            val stack=java.util.ArrayDeque<Pending>()
            stack.add(Pending(root,null,0))
            while(stack.isNotEmpty()){
                val entry=stack.removeLast()
                val node=entry.node
                if(!visited.add(node.id))continue
                ordered.add(CommentThreadRow(node.id,entry.parent,entry.depth.coerceAtMost(3),0))
                children[node.id].orEmpty().asReversed().forEach{stack.add(Pending(it,node.id,entry.depth+1))}
            }
        }
        children[null].orEmpty().forEach{traverse(it)}
        // A cycle has no initial root. Promote its first unseen node exactly once.
        unique.forEach{if(it.id !in visited)traverse(it)}
        val counts=ordered.filter{it.parentId!=null}.groupingBy{it.parentId!!}.eachCount()
        return ordered.map{it.copy(directReplies=counts[it.id]?:0)}
    }
    fun visible(rows:List<CommentThreadRow>,expanded:Set<String>):List<CommentThreadRow>{
        val shown=hashSetOf<String>()
        return rows.filter{row->
            val include=row.parentId==null||(row.parentId in shown&&row.parentId in expanded)
            if(include)shown.add(row.id)
            include
        }
    }
}
