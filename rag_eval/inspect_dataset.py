#!/usr/bin/env python3
"""
Print dataset samples for inspection.
"""

import sys
from pathlib import Path

# Add src to path
sys.path.append(str(Path(__file__).parent / "src"))

from src.dataset.cmrc2018_loader import CMRC2018Loader
from src.dataset.rag_converter import CMRC2018ToRAGConverter
import json


def print_cmrc_samples(num_samples: int = 3):
    """Print raw CMRC2018 samples."""
    print("=" * 60)
    print("CMRC2018 Raw Dataset Samples")
    print("=" * 60)
    
    loader = CMRC2018Loader()
    
    try:
        dataset = loader.load()
        
        for split_name in ['train', 'validation']:
            if split_name in dataset:
                split_data = dataset[split_name]
                print(f"\n📁 Split: {split_name} ({len(split_data)} total samples)")
                print("-" * 40)
                
                for i in range(min(num_samples, len(split_data))):
                    sample = split_data[i]
                    print(f"\n📖 Sample {i+1}:")
                    print(f"   ID: {sample.get('id', 'N/A')}")
                    print(f"   Question: {sample.get('question', 'N/A')}")
                    print(f"   Context: {sample.get('context', 'N/A')[:100]}...")
                    
                    answers = sample.get('answers', {})
                    answer_texts = answers.get('text', [])
                    answer_starts = answers.get('answer_start', [])
                    
                    if answer_texts:
                        print(f"   Answers: {answer_texts}")
                        print(f"   Answer positions: {answer_starts}")
                    else:
                        print("   Answers: None")
                        
    except Exception as e:
        print(f"❌ Error loading CMRC2018 dataset: {e}")
        print("💡 Make sure you have internet connection or local data files.")


def print_rag_samples(num_samples: int = 3):
    """Print converted RAG format samples."""
    print("\n" + "=" * 60)
    print("RAG Format Samples (Converted from CMRC2018)")
    print("=" * 60)
    
    loader = CMRC2018Loader()
    converter = CMRC2018ToRAGConverter()
    
    try:
        dataset = loader.load()
        
        # Convert validation set to RAG format
        if 'validation' in dataset:
            validation_data = dataset['validation']
            samples_list = [sample for sample in validation_data]
            rag_samples = converter.convert_dataset(samples_list[:num_samples])
            
            print(f"\n🔄 Converted {len(rag_samples)} samples to RAG format")
            print("-" * 40)
            
            for i, rag_sample in enumerate(rag_samples):
                print(f"\n📋 RAG Sample {i+1}:")
                print(f"   Sample ID: {rag_sample.sample_id}")
                print(f"   Question: {rag_sample.question}")
                print(f"   Reference Answer: {rag_sample.reference_answer}")
                print(f"   Document ID: {rag_sample.document_id}")
                print(f"   Number of Context Chunks: {len(rag_sample.contexts)}")
                
                if rag_sample.contexts:
                    print(f"   Contexts:")
                    for j, ctx in enumerate(rag_sample.contexts[:2]):  # Show first 2 chunks
                        print(f"     Chunk {j+1}: {ctx[:80]}...")
                    if len(rag_sample.contexts) > 2:
                        print(f"     ... ({len(rag_sample.contexts)-2} more chunks)")
                        
                print(f"   Metadata: {rag_sample.metadata}")
                        
    except Exception as e:
        print(f"❌ Error converting to RAG format: {e}")


def print_local_rag_samples(num_samples: int = 3):
    """Print samples from local RAG dataset if available."""
    print("\n" + "=" * 60)
    print("Local RAG Dataset Samples")
    print("=" * 60)
    
    # Try to find local RAG dataset files
    possible_paths = [
        "data/processed/rag_dataset.json",
        "data/processed/rag_dataset_val.json",
        "data/rag_dataset.json",
    ]
    
    rag_dataset_path = None
    for path in possible_paths:
        if Path(path).exists():
            rag_dataset_path = path
            break
    
    if not rag_dataset_path:
        print("❌ No local RAG dataset found.")
        print("💡 Try running: python run_evaluation.py --quick-test")
        return
    
    print(f"📁 Found local dataset: {rag_dataset_path}")
    
    try:
        with open(rag_dataset_path, 'r', encoding='utf-8') as f:
            data = json.load(f)
        
        print(f"\n📊 Dataset contains {len(data)} samples")
        print("-" * 40)
        
        for i, sample in enumerate(data[:num_samples]):
            print(f"\n📋 Sample {i+1}:")
            print(f"   Sample ID: {sample.get('sample_id', 'N/A')}")
            print(f"   Question: {sample.get('question', 'N/A')}")
            print(f"   Reference Answer: {sample.get('reference_answer', 'N/A')}")
            print(f"   Document ID: {sample.get('document_id', 'N/A')}")
            
            contexts = sample.get('contexts', [])
            print(f"   Number of Context Chunks: {len(contexts)}")
            
            if contexts:
                print(f"   First Context Chunk: {contexts[0][:1000]}...")
                
            metadata = sample.get('metadata', {})
            if metadata:
                print(f"   Metadata: {metadata}")
                
    except Exception as e:
        print(f"❌ Error reading local dataset: {e}")


def main():
    print("🔍 Dataset Sample Inspector")
    print("=" * 60)
    
    num_samples = 3
    
    if len(sys.argv) > 1:
        try:
            num_samples = int(sys.argv[1])
        except ValueError:
            print("Usage: python inspect_dataset.py [num_samples]")
            return
    
    print(f"📊 Showing {num_samples} samples from each format\n")
    
    # Print samples from different sources
    print_cmrc_samples(num_samples)
    print_rag_samples(num_samples) 
    print_local_rag_samples(num_samples)
    
    print("\n" + "=" * 60)
    print("✅ Inspection complete!")
    print("\n💡 Tips:")
    print("   - Raw CMRC2018: Original format with context/question/answers")
    print("   - RAG Format: Converted format with chunked contexts")
    print("   - Local Dataset: Processed data ready for evaluation")


if __name__ == "__main__":
    main()